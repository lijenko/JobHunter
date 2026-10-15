import type { Me, Settings, SettingsOptions, SettingsPreview, SettingsView } from './types'

/** Erro da API com a mensagem já pronta para mostrar (ProblemDetail do backend). */
export class ApiError extends Error {
  readonly status: number

  constructor(status: number, message: string) {
    super(message)
    this.status = status
  }
}

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  const response = await fetch(path, {
    credentials: 'same-origin',
    ...init,
    headers: { Accept: 'application/json', ...(init?.body ? { 'Content-Type': 'application/json' } : {}), ...init?.headers },
  })
  const type = response.headers.get('content-type') ?? ''
  // Sessão expirada: o Spring redireciona para a página de login (HTML)
  if (response.status === 401 || (response.ok && type.includes('text/html'))) {
    window.location.href = '/login'
    throw new ApiError(401, 'Sessão expirada')
  }
  if (!response.ok) {
    let message = `Erro ${response.status}`
    if (type.includes('json')) {
      const problem = (await response.json()) as { title?: string; detail?: string }
      message = problem.detail || problem.title || message
    }
    throw new ApiError(response.status, message)
  }
  if (response.status === 204) {
    return undefined as T
  }
  return (await response.json()) as T
}

export const api = {
  me: () => request<Me>('/api/v1/me'),
  settings: () => request<SettingsView>('/api/v1/settings'),
  settingsOptions: () => request<SettingsOptions>('/api/v1/settings/options'),
  saveSettings: (settings: Settings) =>
    request<SettingsView>('/api/v1/settings', { method: 'PUT', body: JSON.stringify(settings) }),
  previewSettings: (settings: Settings, signal?: AbortSignal) =>
    request<SettingsPreview>('/api/v1/settings/preview', { method: 'POST', body: JSON.stringify(settings), signal }),
}
