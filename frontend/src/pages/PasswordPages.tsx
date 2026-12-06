import { useState, type FormEvent } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { api, ApiError } from '../api/client'
import { Alert, AuthLayout, Field } from '../components/AuthLayout'
import { Button } from '../components/Button'

export function ForgotPasswordPage() {
  const [email, setEmail] = useState('')
  const [sent, setSent] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  const submit = async (e: FormEvent) => {
    e.preventDefault()
    setBusy(true)
    setError(null)
    try {
      await api.forgotPassword(email)
      setSent(true)
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Não foi possível enviar')
    } finally {
      setBusy(false)
    }
  }

  return (
    <AuthLayout title="Esqueci minha senha" footer={<Link className="text-sky-400" to="/login">Voltar ao login</Link>}>
      {sent ? (
        <Alert kind="success">
          Se existir uma conta com este e-mail, enviamos um link para redefinir a senha. Ele vale por 30 minutos.
        </Alert>
      ) : (
        <form onSubmit={submit}>
          {error && <Alert kind="error">{error}</Alert>}
          <Field label="E-mail" type="email" value={email} onChange={setEmail} autoComplete="email" />
          <Button type="submit" disabled={busy} className="w-full">
            {busy ? 'Enviando…' : 'Enviar link'}
          </Button>
        </form>
      )}
    </AuthLayout>
  )
}

export function ResetPasswordPage() {
  const [params] = useSearchParams()
  const token = params.get('token') ?? ''
  const [password, setPassword] = useState('')
  const [confirm, setConfirm] = useState('')
  const [done, setDone] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  const submit = async (e: FormEvent) => {
    e.preventDefault()
    if (password !== confirm) {
      setError('As senhas não conferem')
      return
    }
    setBusy(true)
    setError(null)
    try {
      await api.resetPassword(token, password)
      setDone(true)
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Não foi possível redefinir a senha')
    } finally {
      setBusy(false)
    }
  }

  return (
    <AuthLayout title="Nova senha" footer={<Link className="text-sky-400" to="/login">Ir para o login</Link>}>
      {!token && <Alert kind="error">Link inválido: peça um novo em “Esqueci minha senha”.</Alert>}
      {done ? (
        <Alert kind="success">Senha alterada. Entre com a nova senha.</Alert>
      ) : (
        token && (
          <form onSubmit={submit}>
            {error && <Alert kind="error">{error}</Alert>}
            <Field label="Nova senha" type="password" value={password} onChange={setPassword} autoComplete="new-password" />
            <Field label="Confirme a nova senha" type="password" value={confirm} onChange={setConfirm} autoComplete="new-password" />
            <Button type="submit" disabled={busy} className="w-full">
              {busy ? 'Salvando…' : 'Salvar nova senha'}
            </Button>
          </form>
        )
      )}
    </AuthLayout>
  )
}
