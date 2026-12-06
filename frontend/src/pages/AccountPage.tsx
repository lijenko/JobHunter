import { useEffect, useState, type FormEvent } from 'react'
import { api } from '../api/client'
import type { AiStatus, Me } from '../api/types'
import { Button } from '../components/Button'
import { Card } from '../components/Card'

const input =
  'w-full rounded-lg border border-slate-800 bg-slate-950/40 px-3 py-2 text-sm text-slate-100 placeholder:text-slate-500 focus:border-sky-500 focus:outline-none'

/** Minha conta: senha, exportação dos dados e exclusão (LGPD). */
export function AccountPage({ me }: { me: Me }) {
  return (
    <div className="max-w-2xl space-y-5">
      <header>
        <h1 className="text-xl font-semibold">Minha conta</h1>
        <p className="text-sm text-slate-400">
          {me.email}
          {me.googleLinked && ' · vinculada ao Google'}
          {me.lastLoginAt && ` · último acesso ${new Date(me.lastLoginAt).toLocaleString('pt-BR')}`}
        </p>
      </header>
      <PasswordCard hasPassword={me.hasPassword} email={me.email} />
      {me.role === 'OWNER' && <AiUsageCard />}
      <Card
        title="Meus dados"
        description="Baixe tudo o que a conta guarda: perfil, currículos (texto), configurações, candidaturas, rótulos, vagas favoritas/descartadas e notificações."
      >
        <a
          href="/api/v1/me/export"
          download
          className="inline-block rounded-lg px-4 py-2 text-sm font-medium text-slate-200 ring-1 ring-slate-700 hover:ring-slate-500"
        >
          Baixar meus dados (JSON)
        </a>
      </Card>
      <DeleteCard me={me} />
    </div>
  )
}

function AiUsageCard() {
  const [status, setStatus] = useState<AiStatus | null>(null)
  const [error, setError] = useState<string | null>(null)
  useEffect(() => {
    api.aiStatus().then(setStatus).catch((e: Error) => setError(e.message))
  }, [])

  const u = status?.usage
  return (
    <Card
      title="Inteligência artificial"
      description={
        status?.enabled
          ? `Ligada (${status.model}). Lê cada vaga uma vez e corrige área, nível, tipo de trabalho e vagas afirmativas na nota.`
          : 'Desligada. Para ligar: AI_ENABLED=true e AI_API_KEY=sk-... no .env, depois reinicie o app.'
      }
    >
      {error && <p className="text-sm text-red-300">{error}</p>}
      {status && (
        <dl className="grid gap-2 sm:grid-cols-3">
          <Stat label="Vagas lidas" value={status.analyzedJobs.toLocaleString('pt-BR')} />
          <Stat label="Na fila" value={status.pendingJobs.toLocaleString('pt-BR')} />
          {u && (
            <>
              <Stat
                label="Tokens hoje"
                value={`${u.tokensToday.toLocaleString('pt-BR')} / ${u.dailyTokenBudget.toLocaleString('pt-BR')}`}
              />
              <Stat label="Custo estimado hoje" value={`US$ ${u.estimatedCostTodayUsd.toFixed(4)}`} />
              <Stat label="Leituras hoje" value={String(u.successesToday)} />
              <Stat label="Falhas hoje" value={String(u.failuresToday)} warn={u.failuresToday > 0} />
            </>
          )}
        </dl>
      )}
    </Card>
  )
}

function Stat({ label, value, warn = false }: { label: string; value: string; warn?: boolean }) {
  return (
    <div className="rounded-lg bg-slate-950/40 px-3 py-2">
      <dt className="text-xs text-slate-500">{label}</dt>
      <dd className={`text-sm ${warn ? 'text-amber-300' : 'text-slate-200'}`}>{value}</dd>
    </div>
  )
}

function PasswordCard({ hasPassword, email }: { hasPassword: boolean; email: string }) {
  const [current, setCurrent] = useState('')
  const [next, setNext] = useState('')
  const [message, setMessage] = useState<{ ok: boolean; text: string } | null>(null)

  const submit = async (e: FormEvent) => {
    e.preventDefault()
    try {
      await api.changePassword(current, next)
      setMessage({ ok: true, text: 'Senha alterada.' })
      setCurrent('')
      setNext('')
    } catch (err) {
      setMessage({ ok: false, text: (err as Error).message })
    }
  }

  return (
    <Card title={hasPassword ? 'Trocar senha' : 'Criar senha'} description={hasPassword ? undefined : 'Sua conta entra pelo Google. Crie uma senha para entrar também com e-mail.'}>
      <form onSubmit={submit} className="grid gap-3 md:grid-cols-2">
        <input type="hidden" autoComplete="username" value={email} readOnly />
        {hasPassword && (
          <input
            className={input}
            type="password"
            autoComplete="current-password"
            placeholder="Senha atual"
            value={current}
            onChange={(e) => setCurrent(e.target.value)}
            required
          />
        )}
        <input
          className={input}
          type="password"
          autoComplete="new-password"
          placeholder="Nova senha (mín. 10 caracteres)"
          minLength={10}
          value={next}
          onChange={(e) => setNext(e.target.value)}
          required
        />
        <div className="md:col-span-2">
          <Button type="submit">Salvar senha</Button>
          {message && <span className={`ml-3 text-sm ${message.ok ? 'text-emerald-300' : 'text-red-300'}`}>{message.text}</span>}
        </div>
      </form>
    </Card>
  )
}

function DeleteCard({ me }: { me: Me }) {
  const [confirmEmail, setConfirmEmail] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  if (me.role === 'OWNER') {
    return (
      <Card title="Excluir conta" description="A conta do dono da instância não pode ser excluída por aqui.">
        <p className="text-sm text-slate-500">Para encerrar a instância, pare o serviço e apague o banco de dados.</p>
      </Card>
    )
  }

  const submit = async (e: FormEvent) => {
    e.preventDefault()
    if (!window.confirm('Excluir a conta e TODOS os seus dados? Isso não pode ser desfeito.')) return
    setBusy(true)
    setError(null)
    try {
      await api.deleteAccount(confirmEmail, me.hasPassword ? password : null)
      window.location.hash = '#/login?deleted'
      window.location.reload()
    } catch (err) {
      setError((err as Error).message)
      setBusy(false)
    }
  }

  return (
    <Card
      title="Excluir conta"
      description="Apaga a conta e todos os dados dela (perfil, currículos, configurações, candidaturas, rótulos, notificações). As vagas públicas continuam no sistema. Baixe seus dados antes, se quiser guardá-los."
    >
      <form onSubmit={submit} className="grid gap-3 md:grid-cols-2">
        <input className={input} placeholder="Digite seu e-mail para confirmar" value={confirmEmail} onChange={(e) => setConfirmEmail(e.target.value)} required />
        {me.hasPassword && (
          <input
            className={input}
            type="password"
            autoComplete="current-password"
            placeholder="Senha"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            required
          />
        )}
        <div className="md:col-span-2">
          <button
            type="submit"
            disabled={busy || confirmEmail.trim().toLowerCase() !== me.email.toLowerCase()}
            className="rounded-lg bg-red-600 px-4 py-2 text-sm font-medium text-white hover:bg-red-500 disabled:bg-slate-700 disabled:text-slate-400"
          >
            Excluir minha conta
          </button>
          {error && <span className="ml-3 text-sm text-red-300">{error}</span>}
        </div>
      </form>
    </Card>
  )
}
