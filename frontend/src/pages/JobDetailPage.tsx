import { useEffect, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { api } from '../api/client'
import type { Criterion, JobDetail } from '../api/types'
import { Card } from '../components/Card'
import { ApplyLink, FeedbackControl, ScoreBadge } from '../components/JobCard'
import { TIER_LABEL, jobDates, salaryLabel, scoreTier, seniorityLabel, workModeLabel } from '../lib/jobs'
import { useFeedbackReasons } from '../lib/useJobs'

export function JobDetailPage() {
  const { id = '' } = useParams()
  const [detail, setDetail] = useState<JobDetail | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [tracked, setTracked] = useState<string | null>(null)
  const reasons = useFeedbackReasons()

  useEffect(() => {
    let cancelled = false
    setDetail(null)
    api
      .jobDetail(id)
      .then((d) => {
        if (cancelled) return
        setDetail(d)
        if (!d.job.seenAt) void api.markSeen(id).catch(() => undefined)
      })
      .catch((e: Error) => !cancelled && setError(e.message))
    return () => {
      cancelled = true
    }
  }, [id])

  if (error) return <p className="text-red-300">{error}</p>
  if (!detail) return <p className="text-slate-400">Carregando…</p>

  const { job, evaluation: ev } = detail
  const setJob = (j: typeof job) => setDetail({ ...detail, job: j })
  const facts = [workModeLabel(job.workMode), seniorityLabel(job.seniority), job.location, salaryLabel(job), job.contractInfo]
    .filter(Boolean)
    .join(' · ')

  const track = async () => {
    try {
      await api.trackApplication(job.id)
      setTracked('Candidatura no acompanhamento (status: Salva).')
    } catch (e) {
      setTracked((e as Error).message)
    }
  }

  return (
    <div className="space-y-5">
      <Link to="/radar" className="text-sm text-slate-400 hover:text-white">
        ← Voltar ao radar
      </Link>

      <header className="flex flex-wrap items-start gap-4 rounded-xl border border-slate-800 bg-slate-900/60 p-5">
        <ScoreBadge score={job.matchScore ?? ev.score} large />
        <div className="min-w-0 flex-1">
          <p className="text-sm text-slate-400">{job.company}</p>
          <h1 className="text-xl font-semibold">{job.title}</h1>
          <p className="mt-1 text-sm text-slate-300">{facts}</p>
          <p className="mt-0.5 text-xs text-slate-500">
            {jobDates(job)} · {TIER_LABEL[scoreTier(job.matchScore ?? ev.score)]} · trilha {ev.careerTrackLabel} · DevSecOps{' '}
            {ev.devsecopsScore}/100
          </p>
          {job.archived && job.hiddenReason && <p className="mt-2 text-sm text-amber-300">Oculta para você: {job.hiddenReason}</p>}
          {job.closedAt && <p className="mt-2 text-sm text-red-300">Esta vaga foi encerrada pela fonte.</p>}
          <div className="mt-4 flex flex-wrap items-center gap-2">
            <ApplyLink job={job} />
            <button type="button" onClick={track} className="rounded-lg px-3 py-1.5 text-sm ring-1 ring-slate-700 hover:ring-slate-500">
              Registrar candidatura
            </button>
            <button
              type="button"
              onClick={() => api.setFavorite(job.id, !job.favorite).then(setJob)}
              className="rounded-lg px-3 py-1.5 text-sm ring-1 ring-slate-700 hover:ring-slate-500"
            >
              {job.favorite ? '★ Favorita' : '☆ Favoritar'}
            </button>
            <button
              type="button"
              onClick={() => api.setDiscarded(job.id, !job.discarded).then(setJob)}
              className="rounded-lg px-3 py-1.5 text-sm text-slate-400 ring-1 ring-slate-700 hover:text-red-300"
            >
              {job.discarded ? 'Restaurar' : 'Descartar'}
            </button>
            <FeedbackControl
              jobId={job.id}
              label={detail.feedbackLabel}
              reasons={reasons}
              onChange={(l) => setDetail({ ...detail, feedbackLabel: l })}
            />
          </div>
          {tracked && <p className="mt-2 text-sm text-emerald-300">{tracked}</p>}
        </div>
      </header>

      <Card title="Por que esta vaga é recomendada?" description={ev.summary}>
        <div className="space-y-4">
          {ev.criteria.map((c) => (
            <CriterionRow key={c.key} criterion={c} />
          ))}
        </div>
      </Card>

      <div className="grid gap-5 md:grid-cols-3">
        <ListCard title="Competências que você tem" items={ev.matchedSkills} tone="emerald" empty="Nenhuma identificada." />
        <ListCard title="Transferíveis" items={ev.transferableSkills} tone="sky" empty="—" />
        <ListCard title="Competências ausentes" items={ev.missingSkills} tone="amber" empty="Nenhuma identificada." />
      </div>

      <div className="grid gap-5 md:grid-cols-2">
        <ListCard title="Pontos positivos" items={ev.positives} tone="emerald" empty="—" bullets />
        <ListCard title="Riscos e alertas" items={[...ev.risks, ...ev.penalties]} tone="red" empty="Nenhum." bullets />
      </div>
      {ev.uncertainties.length > 0 && (
        <ListCard
          title="O que a vaga não informa"
          items={ev.uncertainties}
          tone="slate"
          empty=""
          bullets
          description="Tratado como incerteza, não como incompatibilidade."
        />
      )}

      <Card title="Descrição original" description={job.sourceUrl ? <a className="text-sky-300 hover:underline" href={job.sourceUrl} target="_blank" rel="noopener noreferrer">Ver na fonte ↗</a> : undefined}>
        <div className="max-h-[32rem] overflow-y-auto whitespace-pre-wrap text-sm leading-relaxed text-slate-300">
          {detail.description?.trim() || 'A fonte não forneceu descrição.'}
        </div>
      </Card>
    </div>
  )
}

function CriterionRow({ criterion: c }: { criterion: Criterion }) {
  const pct = Math.round(Math.max(0, Math.min(1, c.value)) * 100)
  return (
    <div>
      <div className="flex items-baseline justify-between gap-2 text-sm">
        <span className="font-medium text-slate-200">{c.label}</span>
        <span className="text-slate-300">
          {c.points} <span className="text-xs text-slate-500">/ {Math.round(c.weight)} pts</span>
        </span>
      </div>
      <div className="mt-1 h-2 rounded-full bg-slate-800">
        <div className="h-2 rounded-full bg-sky-500" style={{ width: `${pct}%` }} />
      </div>
      {c.detail && <p className="mt-1 text-xs text-slate-400">{c.detail}</p>}
      {c.evidence.length > 0 && (
        <ul className="mt-1 space-y-0.5 text-xs text-slate-500">
          {c.evidence.slice(0, 4).map((e) => (
            <li key={e} className="truncate" title={e}>
              “{e}”
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}

const TONES = {
  emerald: 'bg-emerald-500/10 text-emerald-200 ring-emerald-500/30',
  sky: 'bg-sky-500/10 text-sky-200 ring-sky-500/30',
  amber: 'bg-amber-500/10 text-amber-200 ring-amber-500/30',
  red: 'bg-red-500/10 text-red-200 ring-red-500/30',
  slate: 'bg-slate-800 text-slate-300 ring-slate-700',
}

function ListCard({ title, items, tone, empty, bullets = false, description }: {
  title: string
  items: string[]
  tone: keyof typeof TONES
  empty: string
  bullets?: boolean
  description?: string
}) {
  return (
    <Card title={title} description={description}>
      {items.length === 0 ? (
        <p className="text-sm text-slate-500">{empty}</p>
      ) : bullets ? (
        <ul className="list-disc space-y-1 pl-5 text-sm text-slate-300">
          {items.map((i) => (
            <li key={i}>{i}</li>
          ))}
        </ul>
      ) : (
        <div className="flex flex-wrap gap-1.5">
          {items.map((i) => (
            <span key={i} className={`rounded-full px-2 py-0.5 text-xs ring-1 ${TONES[tone]}`}>
              {i}
            </span>
          ))}
        </div>
      )}
    </Card>
  )
}
