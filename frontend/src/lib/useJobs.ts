import { useCallback, useEffect, useState } from 'react'
import { api } from '../api/client'
import type { FeedbackLabel, FeedbackReason, Job } from '../api/types'

let reasonsCache: Promise<FeedbackReason[]> | null = null

/** Motivos de 👎 (carregados uma vez por sessão). */
export function useFeedbackReasons(): FeedbackReason[] {
  const [reasons, setReasons] = useState<FeedbackReason[]>([])
  useEffect(() => {
    reasonsCache ??= api.feedbackReasons().catch(() => {
      reasonsCache = null
      return []
    })
    reasonsCache.then(setReasons)
  }, [])
  return reasons
}

/** Lista de vagas com os rótulos do usuário e atualização local após cada ação. */
export function useJobList(load: () => Promise<Job[]>, deps: unknown[]) {
  const [jobs, setJobs] = useState<Job[] | null>(null)
  const [labels, setLabels] = useState<Record<string, FeedbackLabel>>({})
  const [error, setError] = useState<string | null>(null)

  // eslint-disable-next-line react-hooks/exhaustive-deps
  const reload = useCallback(load, deps)

  useEffect(() => {
    let cancelled = false
    setError(null)
    reload()
      .then(async (list) => {
        if (cancelled) return
        setJobs(list)
        const found = await api.feedbackLabels(list.map((j) => j.id)).catch(() => ({}))
        if (!cancelled) setLabels(found)
      })
      .catch((e: Error) => !cancelled && setError(e.message))
    return () => {
      cancelled = true
    }
  }, [reload])

  const replace = (job: Job) => setJobs((list) => list?.map((j) => (j.id === job.id ? job : j)) ?? null)
  const remove = (id: string) => setJobs((list) => list?.filter((j) => j.id !== id) ?? null)
  const setLabel = (id: string, label: FeedbackLabel | null) =>
    setLabels((current) => {
      const next = { ...current }
      if (label) next[id] = label
      else delete next[id]
      return next
    })

  return { jobs, labels, error, replace, remove, setLabel }
}
