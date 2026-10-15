import type { Job } from '../api/types'

const DAY = new Intl.DateTimeFormat('pt-BR', { day: '2-digit', month: '2-digit', timeZone: 'America/Sao_Paulo' })
const DAY_KEY = new Intl.DateTimeFormat('en-CA', { timeZone: 'America/Sao_Paulo' })

/** Data curta (dd/mm), "hoje" ou "ontem" no fuso de Brasília. */
export function shortDate(iso: string | null, now: Date = new Date()): string | null {
  if (!iso) return null
  const date = new Date(iso)
  const key = DAY_KEY.format(date)
  if (key === DAY_KEY.format(now)) return 'hoje'
  if (key === DAY_KEY.format(new Date(now.getTime() - 86_400_000))) return 'ontem'
  return DAY.format(date)
}

/** "publicada 12/10 · coletada hoje": separa o que a fonte informou do que o sistema viu. */
export function jobDates(job: Pick<Job, 'publishedAt' | 'firstSeenAt'>, now: Date = new Date()): string {
  const published = shortDate(job.publishedAt, now)
  const collected = shortDate(job.firstSeenAt, now)
  return `${published ? `publicada ${published}` : 'publicação não informada'} · coletada ${collected}`
}

export type ScoreTier = 'excellent' | 'high' | 'good' | 'partial' | 'low' | 'none'

/** Faixas da especificação: 90+ excelente, 80+ alta, 70+ boa, 60+ parcial. */
export function scoreTier(score: number | null): ScoreTier {
  if (score == null) return 'none'
  if (score >= 90) return 'excellent'
  if (score >= 80) return 'high'
  if (score >= 70) return 'good'
  if (score >= 60) return 'partial'
  return 'low'
}

export const TIER_LABEL: Record<ScoreTier, string> = {
  excellent: 'Excelente',
  high: 'Alta prioridade',
  good: 'Boa oportunidade',
  partial: 'Compatibilidade parcial',
  low: 'Baixa prioridade',
  none: 'Sem avaliação',
}

const MODE: Record<string, string> = { REMOTE: 'Remoto', HYBRID: 'Híbrido', ONSITE: 'Presencial' }
const LEVEL: Record<string, string> = {
  INTERN: 'Estágio',
  TRAINEE: 'Trainee',
  JUNIOR: 'Júnior',
  MID: 'Pleno',
  SENIOR: 'Sênior',
  STAFF: 'Staff',
  PRINCIPAL: 'Principal',
}

export function workModeLabel(mode: string | null): string | null {
  return mode ? (MODE[mode] ?? mode) : null
}

export function seniorityLabel(level: string | null): string | null {
  return level ? (LEVEL[level] ?? level) : null
}

/** Faixa salarial legível (prefere os números extraídos; senão o texto da vaga). */
export function salaryLabel(job: Pick<Job, 'salaryMin' | 'salaryMax' | 'salaryInfo'>): string | null {
  const brl = (v: number) => `R$ ${v.toLocaleString('pt-BR')}`
  if (job.salaryMin && job.salaryMax && job.salaryMin !== job.salaryMax) return `${brl(job.salaryMin)}–${brl(job.salaryMax)}`
  if (job.salaryMin || job.salaryMax) return brl((job.salaryMin ?? job.salaryMax) as number)
  return job.salaryInfo?.trim() || null
}
