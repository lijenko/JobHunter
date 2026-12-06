import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { api } from '../api/client'
import type { RadarWindow } from '../api/types'
import { JobCard } from '../components/JobCard'
import { Toggle } from '../components/Toggle'
import { useFeedbackReasons, useJobList } from '../lib/useJobs'

const WINDOWS: { value: RadarWindow; label: string; hint: string }[] = [
  { value: 'COLLECTED_TODAY', label: 'Coletadas hoje', hint: 'O que o sistema encontrou hoje (a vaga pode ser mais antiga).' },
  { value: 'PUBLISHED_TODAY', label: 'Publicadas hoje', hint: 'Só vagas cuja fonte informa publicação hoje.' },
  { value: 'WEEK', label: 'Últimos 7 dias', hint: 'As melhores da semana.' },
]

/** Meu radar: as 10 melhores vagas para você, pela sua nota, com motivo e ações. */
export function RadarPage() {
  const [window, setWindow] = useState<RadarWindow>('WEEK')
  const [unseenOnly, setUnseenOnly] = useState(false)
  const [limit, setLimit] = useState(() => Number(localStorage.getItem('radar.limit')) || 10)
  const [companyInput, setCompanyInput] = useState('')
  const [company, setCompany] = useState('')
  useEffect(() => {
    const timer = setTimeout(() => setCompany(companyInput.trim()), 350)
    return () => clearTimeout(timer)
  }, [companyInput])
  const reasons = useFeedbackReasons()
  const { jobs, labels, error, replace, remove, setLabel } = useJobList(
    () => api.radar(window, unseenOnly, limit, company),
    [window, unseenOnly, limit, company],
  )

  return (
    <div className="space-y-5">
      <header className="flex flex-wrap items-end justify-between gap-4">
        <div>
          <h1 className="text-xl font-semibold">Meu radar</h1>
          <p className="text-sm text-slate-400">
            As {limit} melhores vagas para você agora — pela sua nota, com as suas regras.{' '}
            <Link className="text-sky-300 hover:underline" to="/jobs">
              Ver todas
            </Link>
          </p>
        </div>
        <div className="w-64">
          <Toggle label="Esconder as que já abri" checked={unseenOnly} onChange={setUnseenOnly} />
        </div>
      </header>

      <div className="flex flex-wrap items-center justify-between gap-3">
        <nav className="flex flex-wrap gap-2" aria-label="Janela">
          {WINDOWS.map((w) => (
            <button
              key={w.value}
              type="button"
              title={w.hint}
              aria-pressed={window === w.value}
              onClick={() => setWindow(w.value)}
              className={`rounded-full px-3 py-1 text-sm ring-1 ${
                window === w.value ? 'bg-sky-600 text-white ring-sky-500' : 'text-slate-300 ring-slate-700 hover:ring-slate-500'
              }`}
            >
              {w.label}
            </button>
          ))}
        </nav>
        <div className="flex flex-wrap items-center gap-3">
          <label className="relative flex items-center">
            <span className="sr-only">Pesquisar por empresa</span>
            <input
              type="search"
              value={companyInput}
              onChange={(e) => setCompanyInput(e.target.value)}
              placeholder="Pesquisar por empresa…"
              aria-label="Pesquisar por empresa"
              className="w-56 rounded-lg border border-slate-800 bg-slate-950/40 px-3 py-1 text-sm text-slate-100 placeholder:text-slate-500"
            />
          </label>
          <label className="flex items-center gap-2 text-sm text-slate-400">
            Mostrar
            <select
              value={limit}
              onChange={(e) => {
                const value = Number(e.target.value)
                setLimit(value)
                localStorage.setItem('radar.limit', String(value))
              }}
              className="rounded-lg border border-slate-800 bg-slate-950/40 px-2 py-1 text-sm text-slate-100"
            >
              {[10, 20, 50].map((n) => (
                <option key={n} value={n}>
                  {n}
                </option>
              ))}
            </select>
          </label>
        </div>
      </div>

      {error && <p className="text-red-300">{error}</p>}
      {!jobs && !error && <p className="text-slate-400">Carregando…</p>}
      {jobs && jobs.length === 0 && company && (
        <p className="rounded-xl border border-slate-800 p-6 text-slate-400">
          Nenhuma vaga de “{company}” nesta janela. Tente “Últimos 7 dias” ou outro nome.
        </p>
      )}
      {jobs && jobs.length === 0 && !company && (
        <p className="rounded-xl border border-slate-800 p-6 text-slate-400">
          Nada aqui por enquanto. Tente outra janela, veja{' '}
          <Link className="text-sky-300 hover:underline" to="/jobs">
            todas as vagas
          </Link>{' '}
          ou ajuste suas{' '}
          <Link className="text-sky-300 hover:underline" to="/settings">
            configurações
          </Link>
          .
        </p>
      )}
      <div className="space-y-3">
        {jobs?.map((job, i) => (
          <JobCard
            key={job.id}
            job={job}
            rank={i + 1}
            label={labels[job.id] ?? null}
            reasons={reasons}
            onJobChange={(j) => (j.discarded ? remove(j.id) : replace(j))}
            onLabelChange={(l) => setLabel(job.id, l)}
          />
        ))}
      </div>
    </div>
  )
}
