import { useEffect, useState, type FormEvent } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { api, ApiError, type AuthProviders } from '../api/client'
import { Alert, AuthLayout, Field } from '../components/AuthLayout'
import { Button } from '../components/Button'

/** Rota do app para depois do login (?next=/settings); só caminhos internos, nunca outro site nem o próprio login. */
export function afterLoginPath(next: string | null): string {
  if (next && next.startsWith('/') && !next.startsWith('//') && !next.startsWith('/login')) return next
  return '/radar'
}

/**
 * Entra e só termina depois que o app confirma a sessão ({@code onLogin} recarrega o usuário); quem leva
 * para o destino é a rota de login, ao ver o usuário logado. Antes, navegar sem esperar devolvia ao login.
 */
export function LoginPage({ onLogin }: { onLogin: () => Promise<unknown> }) {
  const [params] = useSearchParams()
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  const [providers, setProviders] = useState<AuthProviders | null>(null)

  useEffect(() => {
    api.providers().then(setProviders).catch(() => setProviders(null))
  }, [])

  const submit = async (e: FormEvent) => {
    e.preventDefault()
    setBusy(true)
    setError(null)
    try {
      await api.login(email, password)
      const me = await onLogin()
      if (!me) setError('Entrou, mas a sessão não foi confirmada. Verifique se o navegador aceita cookies e tente de novo.')
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Não foi possível entrar')
    } finally {
      setBusy(false)
    }
  }

  return (
    <AuthLayout
      title="Entrar"
      subtitle="Seu headhunter pessoal de vagas de tecnologia."
      footer={
        providers?.registrationEnabled && (
          <>
            Não tem conta? <Link className="text-sky-400 hover:underline" to="/register">Criar conta</Link>
          </>
        )
      }
    >
      {params.has('logout') && <Alert kind="info">Você saiu da sua conta.</Alert>}
      {params.has('deleted') && <Alert kind="info">Sua conta e todos os seus dados foram excluídos.</Alert>}
      {params.has('google-error') && <Alert kind="error">Não foi possível entrar com o Google.</Alert>}
      {params.has('error') && !error && <Alert kind="error">E-mail ou senha incorretos.</Alert>}
      {error && <Alert kind="error">{error}</Alert>}
      <form onSubmit={submit}>
        <Field label="E-mail" type="email" value={email} onChange={setEmail} autoComplete="username" />
        <Field label="Senha" type="password" value={password} onChange={setPassword} autoComplete="current-password" />
        <Button type="submit" disabled={busy} className="w-full">
          {busy ? 'Entrando…' : 'Entrar'}
        </Button>
      </form>
      <p className="mt-3 text-right text-sm">
        <Link className="text-slate-400 hover:text-white" to="/forgot-password">Esqueci minha senha</Link>
      </p>
      {providers?.google && (
        <a
          href="/oauth2/authorization/google"
          className="mt-4 flex w-full items-center justify-center gap-2 rounded-lg border border-slate-700 px-4 py-2 text-sm text-slate-100 hover:border-slate-500"
        >
          Entrar com Google
        </a>
      )}
    </AuthLayout>
  )
}
