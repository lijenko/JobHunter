import { useEffect, useState, type DragEvent, type FormEvent } from 'react'
import { Link } from 'react-router-dom'
import { api } from '../api/client'
import type { Application, ApplicationEvent, ApplicationUpdate, BoardColumn, StatusOption } from '../api/types'
import { Button } from '../components/Button'
import { ScoreBadge } from '../components/JobCard'
import { fromLocalInput, moveCard, removeCard, replaceCard, toLocalInput } from '../lib/applications'

const input =
  'w-full rounded-lg border border-slate-800 bg-slate-950/40 px-3 py-2 text-sm text-slate-100 placeholder:text-slate-500 focus:border-sky-500 focus:outline-none'

/** Kanban de candidaturas: arrastar entre colunas (ou escolher a etapa), detalhes, notas e histórico. */
export function ApplicationsPage() {
  const [board, setBoard] = useState<BoardColumn[] | null>(null)
  const [statuses, setStatuses] = useState<StatusOption[]>([])
  const [selected, setSelected] = useState<Application | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [adding, setAdding] = useState(false)
  const [showClosed, setShowClosed] = useState(false)

  useEffect(() => {
    Promise.all([api.board(), api.applicationStatuses()])
      .then(([b, s]) => {
        setBoard(b)
        setStatuses(s)
      })
      .catch((e: Error) => setError(e.message))
  }, [])

  const move = async (id: string, status: string) => {
    if (!board) return
    const before = board
    setBoard(moveCard(board, id, status))
    try {
      const updated = await api.moveApplication(id, status)
      setBoard((b) => (b ? replaceCard(b, updated) : b))
      if (selected?.id === id) setSelected(updated)
    } catch (e) {
      setBoard(before)
      setError((e as Error).message)
    }
  }

  if (!board) return <p className="text-slate-400">{error ?? 'Carregando…'}</p>

  const activeStatuses = new Set(statuses.filter((s) => s.active).map((s) => s.status))
  const columns = board.filter((c) => showClosed || activeStatuses.size === 0 || activeStatuses.has(c.status) || c.applications.length > 0)
  const total = board.reduce((n, c) => n + c.applications.length, 0)

  return (
    <div className="space-y-4">
      <header className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <h1 className="text-xl font-semibold">Candidaturas</h1>
          <p className="text-sm text-slate-400">
            {total} no acompanhamento. Arraste os cartões entre as etapas. O sistema nunca se candidata por você.
          </p>
        </div>
        <div className="flex items-center gap-3">
          <label className="flex items-center gap-2 text-sm text-slate-400">
            <input type="checkbox" checked={showClosed} onChange={(e) => setShowClosed(e.target.checked)} />
            Mostrar etapas vazias encerradas
          </label>
          <Button onClick={() => setAdding(true)}>Adicionar manualmente</Button>
        </div>
      </header>
      {error && <p className="text-sm text-red-300">{error}</p>}
      {adding && (
        <ManualForm
          statuses={statuses}
          onCancel={() => setAdding(false)}
          onCreated={(a) => {
            setAdding(false)
            setBoard((b) => (b ? replaceCard(b, a) : b))
          }}
        />
      )}

      <div className="flex gap-3 overflow-x-auto pb-4">
        {columns.map((column) => (
          <Column key={column.status} column={column} statuses={statuses} onMove={move} onOpen={setSelected} />
        ))}
      </div>

      {selected && (
        <DetailPanel
          application={selected}
          statuses={statuses}
          onClose={() => setSelected(null)}
          onMove={(status) => move(selected.id, status)}
          onSaved={(a) => {
            setSelected(a)
            setBoard((b) => (b ? replaceCard(b, a) : b))
          }}
          onDeleted={() => {
            setBoard((b) => (b ? removeCard(b, selected.id) : b))
            setSelected(null)
          }}
        />
      )}
    </div>
  )
}

function Column({ column, statuses, onMove, onOpen }: {
  column: BoardColumn
  statuses: StatusOption[]
  onMove: (id: string, status: string) => void
  onOpen: (a: Application) => void
}) {
  const [over, setOver] = useState(false)
  const drop = (e: DragEvent) => {
    e.preventDefault()
    setOver(false)
    const id = e.dataTransfer.getData('text/plain')
    if (id) onMove(id, column.status)
  }
  return (
    <section
      aria-label={column.label}
      onDragOver={(e) => {
        e.preventDefault()
        setOver(true)
      }}
      onDragLeave={() => setOver(false)}
      onDrop={drop}
      className={`flex w-64 shrink-0 flex-col rounded-xl border p-2 ${over ? 'border-sky-500 bg-sky-500/5' : 'border-slate-800 bg-slate-900/40'}`}
    >
      <h2 className="mb-2 flex items-center justify-between px-1 text-sm font-medium text-slate-300">
        {column.label}
        <span className="rounded-full bg-slate-800 px-2 text-xs text-slate-400">{column.applications.length}</span>
      </h2>
      <div className="flex min-h-16 flex-col gap-2">
        {column.applications.map((a) => (
          <article
            key={a.id}
            draggable
            onDragStart={(e) => e.dataTransfer.setData('text/plain', a.id)}
            className="cursor-grab rounded-lg border border-slate-800 bg-slate-950/60 p-2 text-sm active:cursor-grabbing"
          >
            <button type="button" onClick={() => onOpen(a)} className="block w-full text-left">
              <span className="flex items-start gap-2">
                {a.jobMatchScore != null && <ScoreBadge score={a.jobMatchScore} />}
                <span className="min-w-0">
                  <span className="block truncate font-medium text-slate-100">{a.jobTitle}</span>
                  <span className="block truncate text-xs text-slate-400">{a.companyName}</span>
                </span>
              </span>
              {a.nextStep && (
                <span className="mt-1 block truncate text-xs text-amber-300">
                  ⏭ {a.nextStep}
                  {a.nextStepAt && ` · ${new Date(a.nextStepAt).toLocaleString('pt-BR', { dateStyle: 'short', timeStyle: 'short' })}`}
                </span>
              )}
              {a.jobStatus === 'CLOSED' && <span className="mt-1 block text-xs text-red-300">Vaga encerrada</span>}
            </button>
            <select
              aria-label={`Etapa de ${a.jobTitle}`}
              value={a.status}
              onChange={(e) => onMove(a.id, e.target.value)}
              className="mt-2 w-full rounded-md border border-slate-800 bg-slate-950 px-1 py-0.5 text-xs text-slate-300"
            >
              {statuses.map((s) => (
                <option key={s.status} value={s.status}>
                  {s.label}
                </option>
              ))}
            </select>
          </article>
        ))}
      </div>
    </section>
  )
}

function ManualForm({ statuses, onCancel, onCreated }: {
  statuses: StatusOption[]
  onCancel: () => void
  onCreated: (a: Application) => void
}) {
  const [form, setForm] = useState({ companyName: '', jobTitle: '', applyUrl: '', status: statuses[0]?.status ?? 'SAVED' })
  const [error, setError] = useState<string | null>(null)
  const submit = async (e: FormEvent) => {
    e.preventDefault()
    try {
      onCreated(await api.createApplication({ ...form, applyUrl: form.applyUrl || null }))
    } catch (err) {
      setError((err as Error).message)
    }
  }
  return (
    <form onSubmit={submit} className="grid gap-2 rounded-xl border border-slate-800 p-4 md:grid-cols-5">
      <input className={input} required placeholder="Empresa" value={form.companyName} onChange={(e) => setForm({ ...form, companyName: e.target.value })} />
      <input className={input} required placeholder="Cargo" value={form.jobTitle} onChange={(e) => setForm({ ...form, jobTitle: e.target.value })} />
      <input className={input} placeholder="Link (opcional)" value={form.applyUrl} onChange={(e) => setForm({ ...form, applyUrl: e.target.value })} />
      <select className={input} value={form.status} onChange={(e) => setForm({ ...form, status: e.target.value })}>
        {statuses.map((s) => (
          <option key={s.status} value={s.status}>
            {s.label}
          </option>
        ))}
      </select>
      <div className="flex gap-2">
        <Button type="submit">Criar</Button>
        <Button variant="ghost" onClick={onCancel}>
          Cancelar
        </Button>
      </div>
      {error && <p className="text-sm text-red-300 md:col-span-5">{error}</p>}
    </form>
  )
}

function toUpdate(a: Application): ApplicationUpdate {
  return {
    salaryExpectation: a.salaryExpectation,
    negotiatedSalary: a.negotiatedSalary,
    recruiterName: a.recruiterName,
    recruiterContact: a.recruiterContact,
    nextStep: a.nextStep,
    nextStepAt: a.nextStepAt,
    appliedAt: a.appliedAt,
    notes: a.notes,
    feedback: a.feedback,
  }
}

function DetailPanel({ application: a, statuses, onClose, onMove, onSaved, onDeleted }: {
  application: Application
  statuses: StatusOption[]
  onClose: () => void
  onMove: (status: string) => void
  onSaved: (a: Application) => void
  onDeleted: () => void
}) {
  const [form, setForm] = useState<ApplicationUpdate>(toUpdate(a))
  const [events, setEvents] = useState<ApplicationEvent[]>([])
  const [note, setNote] = useState('')
  const [message, setMessage] = useState<string | null>(null)

  useEffect(() => {
    setForm(toUpdate(a))
    api.applicationEvents(a.id).then(setEvents).catch(() => setEvents([]))
  }, [a])

  const set = (patch: Partial<ApplicationUpdate>) => setForm((f) => ({ ...f, ...patch }))
  const num = (v: string) => (v ? Number(v) : null)
  const text = (v: string) => v || null

  const save = async () => {
    try {
      onSaved(await api.updateApplication(a.id, form))
      setMessage('Salvo.')
    } catch (e) {
      setMessage((e as Error).message)
    }
  }

  const addNote = async (e: FormEvent) => {
    e.preventDefault()
    if (!note.trim()) return
    const event = await api.addApplicationNote(a.id, note.trim())
    setEvents((list) => [event, ...list])
    setNote('')
  }

  const remove = async () => {
    if (!window.confirm('Excluir esta candidatura e o histórico dela?')) return
    await api.deleteApplication(a.id)
    onDeleted()
  }

  return (
    <div className="fixed inset-0 z-20 flex justify-end bg-black/50" onClick={onClose}>
      <aside
        role="dialog"
        aria-label={`Candidatura ${a.jobTitle}`}
        onClick={(e) => e.stopPropagation()}
        className="h-full w-full max-w-lg overflow-y-auto border-l border-slate-800 bg-slate-950 p-5"
      >
        <div className="flex items-start justify-between gap-2">
          <div>
            <p className="text-sm text-slate-400">{a.companyName}</p>
            <h2 className="text-lg font-semibold">{a.jobTitle}</h2>
            <div className="mt-1 flex flex-wrap gap-3 text-sm">
              {a.jobId && (
                <Link to={`/jobs/${a.jobId}`} className="text-sky-300 hover:underline">
                  Ver vaga
                </Link>
              )}
              {a.applyUrl && (
                <a href={a.applyUrl} target="_blank" rel="noopener noreferrer" className="text-sky-300 hover:underline">
                  Link da candidatura ↗
                </a>
              )}
            </div>
          </div>
          <button type="button" onClick={onClose} aria-label="Fechar" className="text-slate-400 hover:text-white">
            ✕
          </button>
        </div>

        <label className="mt-4 block text-sm text-slate-300">
          Etapa
          <select className={input} value={a.status} onChange={(e) => onMove(e.target.value)}>
            {statuses.map((s) => (
              <option key={s.status} value={s.status}>
                {s.label}
              </option>
            ))}
          </select>
        </label>

        <div className="mt-4 grid grid-cols-2 gap-3 text-sm text-slate-300">
          <label>
            Próximo passo
            <input className={input} value={form.nextStep ?? ''} onChange={(e) => set({ nextStep: text(e.target.value) })} />
          </label>
          <label>
            Quando (lembrete no Telegram)
            <input
              className={input}
              type="datetime-local"
              value={toLocalInput(form.nextStepAt)}
              onChange={(e) => set({ nextStepAt: fromLocalInput(e.target.value) })}
            />
          </label>
          <label>
            Recrutador(a)
            <input className={input} value={form.recruiterName ?? ''} onChange={(e) => set({ recruiterName: text(e.target.value) })} />
          </label>
          <label>
            Contato
            <input className={input} value={form.recruiterContact ?? ''} onChange={(e) => set({ recruiterContact: text(e.target.value) })} />
          </label>
          <label>
            Pretensão (R$)
            <input className={input} type="number" min={0} value={form.salaryExpectation ?? ''} onChange={(e) => set({ salaryExpectation: num(e.target.value) })} />
          </label>
          <label>
            Negociado (R$)
            <input className={input} type="number" min={0} value={form.negotiatedSalary ?? ''} onChange={(e) => set({ negotiatedSalary: num(e.target.value) })} />
          </label>
          <label className="col-span-2">
            Anotações
            <textarea className={`${input} min-h-20`} value={form.notes ?? ''} onChange={(e) => set({ notes: text(e.target.value) })} />
          </label>
          <label className="col-span-2">
            Feedback recebido
            <textarea className={`${input} min-h-16`} value={form.feedback ?? ''} onChange={(e) => set({ feedback: text(e.target.value) })} />
          </label>
        </div>
        <div className="mt-3 flex items-center gap-3">
          <Button onClick={save}>Salvar</Button>
          <Button variant="ghost" onClick={remove} className="text-red-300">
            Excluir
          </Button>
          {message && <span className="text-sm text-slate-400">{message}</span>}
        </div>

        <h3 className="mt-6 text-sm font-semibold text-slate-200">Histórico</h3>
        <form onSubmit={addNote} className="mt-2 flex gap-2">
          <input className={input} value={note} onChange={(e) => setNote(e.target.value)} placeholder="Registrar interação (ex.: conversa com RH)" />
          <Button type="submit" variant="secondary">
            Adicionar
          </Button>
        </form>
        <ol className="mt-3 space-y-2 border-l border-slate-800 pl-4 text-sm">
          {events.map((ev) => (
            <li key={ev.id}>
              <span className="text-xs text-slate-500">
                {new Date(ev.occurredAt).toLocaleString('pt-BR', { dateStyle: 'short', timeStyle: 'short' })}
              </span>
              <p className="text-slate-300">{ev.description}</p>
            </li>
          ))}
        </ol>
      </aside>
    </div>
  )
}
