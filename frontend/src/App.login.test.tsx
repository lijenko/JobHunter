// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import { HashRouter } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

const me = {
  id: 'u1',
  email: 'dono@teste.com',
  displayName: null,
  role: 'OWNER',
  hasPassword: true,
  googleLinked: false,
  lastLoginAt: null,
  termsAccepted: true,
  termsVersion: '2026-10',
  termsAcceptedAt: null,
}

let loggedIn = false

vi.mock('./api/client', () => {
  class ApiError extends Error {
    status: number
    constructor(status: number, message: string) {
      super(message)
      this.status = status
    }
  }
  return {
    ApiError,
    goToLogin: vi.fn(),
    api: {
      // A sessão só existe depois do POST /login, e a confirmação demora um pouco (como na rede)
      me: vi.fn(() =>
        new Promise((resolve, reject) =>
          setTimeout(() => (loggedIn ? resolve(me) : reject(new ApiError(401, 'Sessão expirada'))), 30),
        ),
      ),
      login: vi.fn(async () => {
        loggedIn = true
        return { email: me.email }
      }),
      providers: vi.fn(async () => ({
        google: false,
        registrationEnabled: false,
        inviteRequired: false,
        minPasswordLength: 10,
        termsVersion: '2026-10',
        operatorName: '',
        contactEmail: '',
      })),
      radar: vi.fn(async () => []),
      feedbackReasons: vi.fn(async () => []),
      feedbackLabels: vi.fn(async () => ({})),
      logout: vi.fn(async () => undefined),
    },
  }
})

import { App } from './App'

describe('login', () => {
  beforeEach(() => {
    loggedIn = false
    window.location.hash = '#/login?next=/radar'
  })
  afterEach(() => cleanup())

  it('um único clique em Entrar leva ao radar (não volta para o login)', async () => {
    render(
      <HashRouter>
        <App />
      </HashRouter>,
    )
    fireEvent.change(await screen.findByLabelText('E-mail'), { target: { value: 'dono@teste.com' } })
    fireEvent.change(screen.getByLabelText('Senha'), { target: { value: 'senha-forte-123' } })
    fireEvent.click(screen.getByRole('button', { name: 'Entrar' }))

    expect(await screen.findByRole('heading', { name: 'Meu radar' })).toBeTruthy()
    expect(window.location.hash).toBe('#/radar')
  })
})
