import { useState } from 'react'
import { Link } from 'react-router-dom'
import { api } from '../api/client'
import type { FeedbackLabel, FeedbackReason, Job } from '../api/types'
import { TIER_LABEL, jobDates, salaryLabel, scoreTier, seniorityLabel, workModeLabel } from '../lib/jobs'

const TIER_STYLE = {
  excellent: 'bg-emerald-500/15 text-emerald-300 ring-emerald-500/40',
  high: 'bg-sky-500/15 text-sky-300 ring-sky-500/40',
  good: 'bg-cyan-500/10 text-cyan-300 ring-cyan-500/30',
  partial: 'bg-amber-500/10 text-amber-300 ring-amber-500/30',
  low: 'bg-slate-700/40 text-slate-400 ring-slate-600',
  none: 'bg-slate-800 text-slate-500 ring-slate-700',
}

export function ScoreBadge({ score, large = false }: { score: number | null; large?: boolean }) {
  const tier = scoreTier(score)
  return (
    <span
      title={TIER_LABEL[tier]}
      className={`inline-flex shrink-0 items-center justify-center rounded-lg font-semibold ring-1 ${TIER_STYLE[tier]} ${
        large ? 'h-14 w-14 text-xl' : 'h-10 w-10 text-sm'
      }`}
    >
      {score ?? '—'}
    </span>
  )
}

/** 👍 / 👎 (com motivo). Rotular não esconde a vaga: serve para medir a qualidade do ranking. */
export function FeedbackControl({ jobId, label, reasons, onChange }: {
  jobId: string
  label: FeedbackLabel | null
  reasons: FeedbackReason[]
  onChange: (label: FeedbackLabel | null) => void
}) {
  const [askReason, setAskReason] = useState(false)
  const [busy, setBusy] = useState(false)

  const run = async (action: () => Promise<unknown>, next: FeedbackLabel | null) => {
    setBusy(true)
    try {
      await action()
      onChange(next)
    } finally {
      setBusy(false)
      setAskReason(false)
    }
  }

  const base = 'rounded-md px-2 py-1 text-sm ring-1 transition-colors disabled:opacity-50'
  return (
    <span className="inline-flex items-center gap-1">
      <button
        type="button"
        disabled={busy}
        title="Relevante para mim"
        aria-pressed={label === 'RELEVANT'}
        onClick={() => run(() => (label === 'RELEVANT' ? api.unlabel(jobId) : api.label(jobId, 'RELEVANT')), label === 'RELEVANT' ? null : 'RELEVANT')}
        className={`${base} ${label === 'RELEVANT' ? 'bg-emerald-500/20 ring-emerald-500/50' : 'ring-slate-700 hover:ring-slate-500'}`}
      >
        👍
      </button>
      <button
        type="button"
        disabled={busy}
        title="Não é para mim"
        aria-pressed={label === 'IRRELEVANT'}
        onClick={() => (label === 'IRRELEVANT' ? run(() => api.unlabel(jobId), null) : setAskReason((v) => !v))}
        className={`${base} ${label === 'IRRELEVANT' ? 'bg-red-500/20 ring-red-500/50' : 'ring-slate-700 hover:ring-slate-500'}`}
      >
        👎
      </button>
      {askReason && (
        <select
          autoFocus
          disabled={busy}
          defaultValue=""
          aria-label="Motivo"
          onChange={(e) => run(() => api.label(jobId, 'IRRELEVANT', e.target.value || null), 'IRRELEVANT')}
          className="rounded-md border border-slate-700 bg-slate-950 px-2 py-1 text-xs text-slate-200"
        >
          <option value="" disabled>
            Por quê?
          </option>
          {reasons.map((r) => (
            <option key={r.value} value={r.value}>
              {r.label}
            </option>
          ))}
        </select>
      )}
    </span>
  )
}

/** Abre o link oficial e registra o clique (métrica do piloto). */
export function ApplyLink({ job, className = '' }: { job: Job; className?: string }) {
  return (
    <a
      href={job.applyUrl}
      target="_blank"
      rel="noopener noreferrer"
      onClick={() => void api.applyClick(job.id).catch(() => undefined)}
      className={`rounded-lg bg-sky-600 px-3 py-1.5 text-sm font-medium text-white hover:bg-sky-500 ${className}`}
    >
      Candidatar-se ↗
    </a>
  )
}

export function JobCard({ job, rank, label, reasons, onJobChange, onLabelChange }: {
  job: Job
  rank?: number
  label: FeedbackLabel | null
  reasons: FeedbackReason[]
  onJobChange: (job: Job) => void
  onLabelChange: (label: FeedbackLabel | null) => void
}) {
  const facts = [
    job.company,
    job.location,
    workModeLabel(job.workMode),
    seniorityLabel(job.seniority),
    salaryLabel(job) ?? (job.salaryEstimate ? `~${job.salaryEstimate} (estimado)` : null),
  ]
    .filter(Boolean)
    .join(' · ')

  return (
    <article
      className={`flex gap-4 rounded-xl border bg-slate-900/60 p-4 ${
        job.urgent ? 'border-red-500/50' : 'border-slate-800'
      } ${job.seenAt ? 'opacity-80' : ''}`}
    >
      <div className="flex flex-col items-center gap-1">
        {rank != null && <span className="text-xs text-slate-500">#{rank}</span>}
        <ScoreBadge score={job.matchScore} />
      </div>
      <div className="min-w-0 flex-1">
        <div className="flex flex-wrap items-center gap-2">
          {job.urgent && <span className="rounded bg-red-500/20 px-1.5 py-0.5 text-xs font-semibold text-red-300">URGÊNCIA</span>}
          {!job.seenAt && <span className="rounded bg-sky-500/15 px-1.5 py-0.5 text-xs text-sky-300">nova</span>}
          {job.applyClickedAt && <span className="rounded bg-emerald-500/15 px-1.5 py-0.5 text-xs text-emerald-300">link aberto</span>}
          <Link to={`/jobs/${job.id}`} className="font-medium text-slate-100 hover:text-sky-300">
            {job.title}
          </Link>
        </div>
        <p className="mt-1 truncate text-sm text-slate-400">{facts}</p>
        <p className="mt-0.5 text-xs text-slate-500">{jobDates(job)}</p>
        {job.archived && job.hiddenReason && <p className="mt-1 text-xs text-amber-300/80">Oculta: {job.hiddenReason}</p>}
        <div className="mt-3 flex flex-wrap items-center gap-2">
          <ApplyLink job={job} />
          <Link to={`/jobs/${job.id}`} className="rounded-lg px-3 py-1.5 text-sm text-slate-300 ring-1 ring-slate-700 hover:ring-slate-500">
            Por que esta vaga?
          </Link>
          <button
            type="button"
            title={job.favorite ? 'Remover dos favoritos' : 'Favoritar'}
            onClick={() => api.setFavorite(job.id, !job.favorite).then(onJobChange)}
            className="rounded-md px-2 py-1 text-sm ring-1 ring-slate-700 hover:ring-slate-500"
          >
            {job.favorite ? '★' : '☆'}
          </button>
          <button
            type="button"
            title={job.discarded ? 'Restaurar' : 'Descartar (não aparece mais para você)'}
            onClick={() => api.setDiscarded(job.id, !job.discarded).then(onJobChange)}
            className="rounded-md px-2 py-1 text-sm text-slate-400 ring-1 ring-slate-700 hover:text-red-300 hover:ring-slate-500"
          >
            {job.discarded ? 'Restaurar' : 'Descartar'}
          </button>
          <FeedbackControl jobId={job.id} label={label} reasons={reasons} onChange={onLabelChange} />
        </div>
      </div>
    </article>
  )
}
