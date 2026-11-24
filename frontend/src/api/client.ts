import type {
  AiStatus,
  Application,
  ApplicationEvent,
  ApplicationStatus,
  ApplicationUpdate,
  BoardColumn,
  Experience,
  ExperienceInput,
  FeedbackLabel,
  FeedbackReason,
  Job,
  JobDetail,
  LearnedFeature,
  Me,
  Page,
  Profile,
  ProfileUpdate,
  RadarWindow,
  ResumeImport,
  ResumeSuggestions,
  Settings,
  SettingsOptions,
  SettingsPreview,
  SettingsView,
  Skill,
  SkillInput,
  SkillProficiency,
  StatusOption,
  Visibility,
} from './types'

/** Erro da API com a mensagem já pronta para mostrar (ProblemDetail do backend). */
export class ApiError extends Error {
  readonly status: number

  constructor(status: number, message: string) {
    super(message)
    this.status = status
  }
}

/** Token CSRF: o servidor o entrega no cookie XSRF-TOKEN e toda escrita o devolve no cabeçalho. */
function xsrfToken(): string {
  const match = document.cookie.match(/(?:^|; )XSRF-TOKEN=([^;]+)/)
  return match ? decodeURIComponent(match[1]) : ''
}

async function ensureCsrf(): Promise<string> {
  let token = xsrfToken()
  if (!token) {
    await fetch('/api/v1/auth/csrf', { credentials: 'same-origin', headers: { Accept: 'application/json' } })
    token = xsrfToken()
  }
  return token
}

const PUBLIC_ROUTES = ['#/login', '#/register', '#/forgot-password', '#/reset-password', '#/terms', '#/privacy']

/** Sessão expirada: leva para o login guardando para onde voltar. */
export function goToLogin() {
  if (PUBLIC_ROUTES.some((r) => window.location.hash.startsWith(r))) return
  const next = encodeURIComponent(window.location.hash.replace(/^#/, '') || '/radar')
  window.location.hash = `#/login?next=${next}`
}

async function send(path: string, init: RequestInit = {}): Promise<Response> {
  const method = (init.method ?? 'GET').toUpperCase()
  const headers: Record<string, string> = {
    Accept: 'application/json',
    'X-Requested-With': 'XMLHttpRequest',
    ...(init.headers as Record<string, string> | undefined),
  }
  if (!['GET', 'HEAD', 'OPTIONS'].includes(method)) {
    headers['X-XSRF-TOKEN'] = await ensureCsrf()
  }
  return fetch(path, { credentials: 'same-origin', ...init, headers })
}

async function request<T>(path: string, init?: RequestInit, opts: { redirectOn401?: boolean } = {}): Promise<T> {
  const body = init?.body
  const response = await send(path, {
    ...init,
    headers: { ...(typeof body === 'string' ? { 'Content-Type': 'application/json' } : {}), ...init?.headers },
  })
  const type = response.headers.get('content-type') ?? ''
  if (response.status === 401 || (response.ok && type.includes('text/html'))) {
    if (opts.redirectOn401 !== false) goToLogin()
    throw new ApiError(401, await problemMessage(response, 'Sessão expirada'))
  }
  if (!response.ok) {
    throw new ApiError(response.status, await problemMessage(response, `Erro ${response.status}`))
  }
  if (response.status === 204 || response.status === 202 || !type.includes('json')) {
    return undefined as T
  }
  return (await response.json()) as T
}

async function problemMessage(response: Response, fallback: string): Promise<string> {
  const type = response.headers.get('content-type') ?? ''
  if (!type.includes('json')) return fallback
  const problem = (await response.json()) as { title?: string; detail?: string }
  return problem.detail || problem.title || fallback
}

export interface AuthProviders {
  google: boolean
  registrationEnabled: boolean
  inviteRequired: boolean
  minPasswordLength: number
  termsVersion: string
  operatorName: string
  contactEmail: string
}

export const api = {
  me: () => request<Me>('/api/v1/me', undefined, { redirectOn401: false }),
  providers: () => request<AuthProviders>('/api/v1/auth/providers'),
  login: (email: string, password: string) =>
    request<{ email: string }>(
      '/login',
      {
        method: 'POST',
        headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
        body: new URLSearchParams({ username: email, password }),
      },
      { redirectOn401: false },
    ),
  logout: () => request<void>('/logout', { method: 'POST' }, { redirectOn401: false }),
  register: (email: string, password: string, displayName: string, inviteCode: string, acceptTerms: boolean) =>
    request<{ email: string }>('/api/v1/auth/register', {
      method: 'POST',
      body: JSON.stringify({ email, password, displayName, inviteCode, acceptTerms }),
    }),
  forgotPassword: (email: string) =>
    request<void>('/api/v1/auth/password/forgot', { method: 'POST', body: JSON.stringify({ email }) }),
  resetPassword: (token: string, newPassword: string) =>
    request<void>('/api/v1/auth/password/reset', { method: 'POST', body: JSON.stringify({ token, newPassword }) }),
  changePassword: (currentPassword: string, newPassword: string) =>
    request<void>('/api/v1/me/password', { method: 'POST', body: JSON.stringify({ currentPassword, newPassword }) }),
  settings: () => request<SettingsView>('/api/v1/settings'),
  settingsOptions: () => request<SettingsOptions>('/api/v1/settings/options'),
  saveSettings: (settings: Settings) =>
    request<SettingsView>('/api/v1/settings', { method: 'PUT', body: JSON.stringify(settings) }),
  previewSettings: (settings: Settings, signal?: AbortSignal) =>
    request<SettingsPreview>('/api/v1/settings/preview', { method: 'POST', body: JSON.stringify(settings), signal }),

  // Vagas
  radar: (window: RadarWindow, unseenOnly: boolean, limit = 10, company = '') => {
    const query = new URLSearchParams({ window, unseenOnly: String(unseenOnly), limit: String(limit) })
    if (company.trim()) query.set('company', company.trim())
    return request<Job[]>(`/api/v1/jobs/radar?${query}`)
  },
  jobs: (params: { visibility: Visibility; sort: string; page: number; size?: number; q?: string }) => {
    const query = new URLSearchParams({ sort: params.sort, page: String(params.page), size: String(params.size ?? 20) })
    if (params.q) {
      query.set('q', params.q)
      return request<Page<Job>>(`/api/v1/jobs/search?${query}`)
    }
    query.set('visibility', params.visibility)
    return request<Page<Job>>(`/api/v1/jobs?${query}`)
  },
  jobDetail: (id: string) => request<JobDetail>(`/api/v1/jobs/${id}/detail`),
  markSeen: (id: string) => request<Job>(`/api/v1/jobs/${id}/seen`, { method: 'POST' }),
  applyClick: (id: string) => request<Job>(`/api/v1/jobs/${id}/apply-click`, { method: 'POST' }),
  setFavorite: (id: string, on: boolean) =>
    request<Job>(`/api/v1/jobs/${id}/favorite`, { method: on ? 'POST' : 'DELETE' }),
  setDiscarded: (id: string, on: boolean) =>
    request<Job>(`/api/v1/jobs/${id}/discard`, { method: on ? 'POST' : 'DELETE' }),
  feedbackReasons: () => request<FeedbackReason[]>('/api/v1/feedback/reasons'),
  feedbackLabels: (jobIds: string[]) =>
    jobIds.length === 0
      ? Promise.resolve({} as Record<string, FeedbackLabel>)
      : request<Record<string, FeedbackLabel>>(`/api/v1/feedback/labels?jobIds=${jobIds.join(',')}`),
  label: (id: string, label: FeedbackLabel, reason?: string | null) =>
    request<unknown>(`/api/v1/jobs/${id}/feedback`, {
      method: 'PUT',
      body: JSON.stringify({ label, reason: reason ?? null }),
    }),
  unlabel: (id: string) => request<void>(`/api/v1/jobs/${id}/feedback`, { method: 'DELETE' }),
  trackApplication: (jobId: string) =>
    request<{ id: string }>(`/api/v1/applications/from-job/${jobId}`, { method: 'POST' }),

  // Perfil
  profile: () => request<Profile>('/api/v1/profile'),
  saveProfile: (update: ProfileUpdate) =>
    request<Profile>('/api/v1/profile', { method: 'PUT', body: JSON.stringify(update) }),
  addSkill: (skill: SkillInput) =>
    request<Skill>('/api/v1/profile/skills', { method: 'POST', body: JSON.stringify(skill) }),
  addSkills: (names: string[], proficiency: SkillProficiency, source: 'RESUME' | 'MANUAL') =>
    request<Skill[]>('/api/v1/profile/skills/bulk', {
      method: 'POST',
      body: JSON.stringify({ names, proficiency, source }),
    }),
  updateSkill: (id: string, skill: SkillInput) =>
    request<Skill>(`/api/v1/profile/skills/${id}`, { method: 'PUT', body: JSON.stringify(skill) }),
  deleteSkill: (id: string) => request<void>(`/api/v1/profile/skills/${id}`, { method: 'DELETE' }),
  saveExperience: (id: string | null, input: ExperienceInput) =>
    request<Experience>(id ? `/api/v1/profile/experiences/${id}` : '/api/v1/profile/experiences', {
      method: id ? 'PUT' : 'POST',
      body: JSON.stringify(input),
    }),
  deleteExperience: (id: string) => request<void>(`/api/v1/profile/experiences/${id}`, { method: 'DELETE' }),
  importResume: (file: File) => {
    const form = new FormData()
    form.append('file', file)
    return request<ResumeImport>('/api/v1/profile/resumes', { method: 'POST', body: form })
  },
  deleteResume: (id: string) => request<void>(`/api/v1/profile/resumes/${id}`, { method: 'DELETE' }),

  // Candidaturas
  board: () => request<BoardColumn[]>('/api/v1/applications/board'),
  applicationStatuses: () => request<StatusOption[]>('/api/v1/applications/statuses'),
  createApplication: (input: { companyName: string; jobTitle: string; applyUrl: string | null; status: ApplicationStatus }) =>
    request<Application>('/api/v1/applications', { method: 'POST', body: JSON.stringify(input) }),
  updateApplication: (id: string, update: ApplicationUpdate) =>
    request<Application>(`/api/v1/applications/${id}`, { method: 'PUT', body: JSON.stringify(update) }),
  moveApplication: (id: string, status: ApplicationStatus, note?: string) =>
    request<Application>(`/api/v1/applications/${id}/status`, {
      method: 'POST',
      body: JSON.stringify({ status, note: note ?? null }),
    }),
  addApplicationNote: (id: string, text: string) =>
    request<ApplicationEvent>(`/api/v1/applications/${id}/notes`, { method: 'POST', body: JSON.stringify({ text }) }),
  applicationEvents: (id: string) => request<ApplicationEvent[]>(`/api/v1/applications/${id}/events`),
  deleteApplication: (id: string) => request<void>(`/api/v1/applications/${id}`, { method: 'DELETE' }),

  // IA
  learned: () => request<LearnedFeature[]>('/api/v1/feedback/learned'),
  aiStatus: () => request<AiStatus>('/api/v1/ai/status'),
  analyzeJobWithAi: (id: string) => request<JobDetail>(`/api/v1/jobs/${id}/ai-analyze`, { method: 'POST' }),
  resumeSuggestions: (resumeId: string) =>
    request<ResumeSuggestions>(`/api/v1/profile/resumes/${resumeId}/ai-suggestions`, { method: 'POST' }),

  // Conta (LGPD)
  acceptTerms: (version: string) =>
    request<Me>('/api/v1/me/terms', { method: 'POST', body: JSON.stringify({ version }) }),
  deleteAccount: (confirmEmail: string, password: string | null) =>
    request<void>('/api/v1/me', { method: 'DELETE', body: JSON.stringify({ confirmEmail, password }) }),
}