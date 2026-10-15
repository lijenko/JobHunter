import type { Me, Settings, SettingsOptions, SettingsPreview, SettingsView } from './types'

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

const PUBLIC_ROUTES = ['#/login', '#/register', '#/forgot-password', '#/reset-password']

/** Sessão expirada: leva para o login guardando para onde voltar. */
export function goToLogin() {
  if (PUBLIC_ROUTES.some((r) => window.location.hash.startsWith(r))) return
  const next = encodeURIComponent(window.location.hash.replace(/^#/, '') || '/settings')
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
  register: (email: string, password: string, displayName: string, inviteCode: string) =>
    request<{ email: string }>('/api/v1/auth/register', {
      method: 'POST',
      body: JSON.stringify({ email, password, displayName, inviteCode }),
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
}