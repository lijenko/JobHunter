import { useEffect, useState } from 'react'
import { api } from '../api/client'
import type { Visibility } from '../api/types'
import { Button } from '../components/Button'
import { JobCard } from '../components/JobCard'
import { useFeedbackReasons, useJobList } from '../lib/useJobs'

const TABS: { value: Visibility; label: string }[] = [
  { value: 'VISIBLE', label: 'Visíveis' },
  { value: 'ARCHIVED', label: 'Ocultas pelas regras' },
  { value: 'DISCARDED', label: 'Descartadas' },
]

const SORTS = [
  { value: 'matchScore,desc', label: 'Compatibilidade' },
  { value: 'firstSeenAt,desc', label: 'Coletadas recentemente' },
  { value: 'publishedAt,desc', label: 'Publicação mais recente' },
]

/** Todas as vagas do usuário: abas por visibilidade, busca, ordenação e paginação. */
export function JobsPage() {
  const [visibility, setVisibility] = useState<Visibility>('VISIBLE')
  const [sort, setSort] = useState(SORTS[0].value)
  const [page, setPage] = useState(0)
  const [query, setQuery] = useState('')
  const [q, setQ] = useState('')
  const [total, setTotal] = useState({ elements: 0, pages: 0 })
  const reasons = useFeedbackReasons()

  useEffect(() => {
    const t = setTimeout(() => {
      setQ(query.trim())
      setPage(0)
    }, 350)
    return () => clearTimeout(t)
  }, [query])

  const { jobs, labels, error, replace, remove, setLabel } = useJobList(
    () =>
      api.jobs({ visibility, sort, page, q: q || undefined }).then((p) => {
        setTotal({ elements: p.totalElements, pages: p.totalPages })
        return p.content
      }),
    [visibility, sort, page, q],
  )

  return (
    <div className="space-y-5">
      <header className="flex flex-wrap items-end justify-between gap-4">
        <div>
          <h1 className="text-xl font-semibold">Vagas</h1>
          <p className="text-sm text-slate-400">{total.elements} encontradas</p>
        </div>
        <div className="flex flex-wrap gap-2">
          <input
            type="search"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Buscar por cargo, empresa, tecnologia…"
            className="w-72 rounded-lg border border-slate-800 bg-slate-950/40 px-3 py-2 text-sm placeholder:text-slate-500 focus:border-sky-500 focus:outline-none"
          />
          <select
            value={sort}
            onChange={(e) => {
              setSort(e.target.value)
              setPage(0)
            }}
            aria-label="Ordenar por"
            className="rounded-lg border border-slate-800 bg-slate-950/40 px-2 py-2 text-sm"
          >
            {SORTS.map((s) => (
              <option key={s.value} value={s.value}>
                {s.label}
              </option>
            ))}
          </select>
        </div>
      </header>

      {!q && (
        <nav className="flex gap-1 border-b border-slate-800">
          {TABS.map((t) => (
            <button
              key={t.value}
              type="button"
              aria-pressed={visibility === t.value}
              onClick={() => {
                setVisibility(t.value)
                setPage(0)
              }}
              className={`-mb-px border-b-2 px-3 py-2 text-sm ${
                visibility === t.value ? 'border-sky-500 text-white' : 'border-transparent text-slate-400 hover:text-white'
              }`}
            >
              {t.label}
            </button>
          ))}
        </nav>
      )}

      {error && <p className="text-red-300">{error}</p>}
      {!jobs && !error && <p className="text-slate-400">Carregando…</p>}
      {jobs?.length === 0 && <p className="text-slate-400">Nenhuma vaga.</p>}
      <div className="space-y-3">
        {jobs?.map((job) => (
          <JobCard
            key={job.id}
            job={job}
            label={labels[job.id] ?? null}
            reasons={reasons}
            onJobChange={(j) => (j.discarded !== job.discarded ? remove(j.id) : replace(j))}
            onLabelChange={(l) => setLabel(job.id, l)}
          />
        ))}
      </div>

      {total.pages > 1 && (
        <div className="flex items-center justify-center gap-3">
          <Button variant="secondary" disabled={page === 0} onClick={() => setPage((p) => p - 1)}>
            Anterior
          </Button>
          <span className="text-sm text-slate-400">
            {page + 1} de {total.pages}
          </span>
          <Button variant="secondary" disabled={page + 1 >= total.pages} onClick={() => setPage((p) => p + 1)}>
            Próxima
          </Button>
        </div>
      )}
    </div>
  )
}
