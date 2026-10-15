import { useEffect, useState, type FormEvent } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { api, ApiError, type AuthProviders } from '../api/client'
import { Alert, AuthLayout, Field } from '../components/AuthLayout'
import { Button } from '../components/Button'

export function RegisterPage({ onLogin }: { onLogin: () => Promise<unknown> }) {
  const navigate = useNavigate()
  const [providers, setProviders] = useState<AuthProviders | null>(null)
  const [name, setName] = useState('')
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [confirm, setConfirm] = useState('')
  const [invite, setInvite] = useState('')
  const [accepted, setAccepted] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  useEffect(() => {
    api.providers().then(setProviders).catch(() => setProviders(null))
  }, [])

  const submit = async (e: FormEvent) => {
    e.preventDefault()
    if (password !== confirm) {
      setError('As senhas não conferem')
      return
    }
    setBusy(true)
    setError(null)
    try {
      await api.register(email, password, name, invite, accepted)
      await api.login(email, password)
      await onLogin() // espera a sessão antes de navegar (senão a rota protegida devolve ao login)
      navigate('/profile')
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Não foi possível criar a conta')
    } finally {
      setBusy(false)
    }
  }

  if (providers && !providers.registrationEnabled) {
    return (
      <AuthLayout title="Cadastro fechado" footer={<Link className="text-sky-400" to="/login">Voltar ao login</Link>}>
        <p className="text-sm text-slate-300">Esta instância não está aceitando novas contas.</p>
      </AuthLayout>
    )
  }

  return (
    <AuthLayout
      title="Criar conta"
      subtitle="Depois você configura o perfil e as regras de vagas."
      footer={<>Já tem conta? <Link className="text-sky-400 hover:underline" to="/login">Entrar</Link></>}
    >
      {error && <Alert kind="error">{error}</Alert>}
      <form onSubmit={submit}>
        <Field label="Nome" value={name} onChange={setName} autoComplete="name" required={false} />
        <Field label="E-mail" type="email" value={email} onChange={setEmail} autoComplete="email" />
        <Field
          label="Senha"
          type="password"
          value={password}
          onChange={setPassword}
          autoComplete="new-password"
          hint={`Mínimo de ${providers?.minPasswordLength ?? 10} caracteres; não use o seu e-mail.`}
        />
        <Field label="Confirme a senha" type="password" value={confirm} onChange={setConfirm} autoComplete="new-password" />
        {providers?.inviteRequired && (
          <Field label="Código de convite" value={invite} onChange={setInvite} hint="Acesso por convite durante o piloto." />
        )}
        <label className="mb-4 flex items-start gap-2 text-sm text-slate-300">
          <input type="checkbox" className="mt-1" checked={accepted} onChange={(e) => setAccepted(e.target.checked)} required />
          <span>
            Li e aceito os{' '}
            <Link className="text-sky-400 hover:underline" to="/terms" target="_blank">
              termos de uso
            </Link>{' '}
            e a{' '}
            <Link className="text-sky-400 hover:underline" to="/privacy" target="_blank">
              política de privacidade
            </Link>
            .
          </span>
        </label>
        <Button type="submit" disabled={busy || !accepted} className="w-full">
          {busy ? 'Criando…' : 'Criar conta'}
        </Button>
      </form>
    </AuthLayout>
  )
}
