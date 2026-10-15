import type { Application, ApplicationStatus, BoardColumn } from '../api/types'

/** ISO (UTC) → valor de <input type="datetime-local"> no fuso do navegador. */
export function toLocalInput(iso: string | null): string {
  if (!iso) return ''
  const d = new Date(iso)
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`
}

/** Valor de <input type="datetime-local"> → ISO (UTC); vazio vira null. */
export function fromLocalInput(value: string): string | null {
  return value ? new Date(value).toISOString() : null
}

/** Move o cartão para outra coluna sem recarregar o quadro (o servidor confirma depois). */
export function moveCard(board: BoardColumn[], id: string, status: ApplicationStatus, updated?: Application): BoardColumn[] {
  const card = updated ?? board.flatMap((c) => c.applications).find((a) => a.id === id)
  if (!card) return board
  const label = board.find((c) => c.status === status)?.label ?? card.statusLabel
  const moved = { ...card, status, statusLabel: label }
  return board.map((column) => {
    const without = column.applications.filter((a) => a.id !== id)
    return column.status === status ? { ...column, applications: [moved, ...without] } : { ...column, applications: without }
  })
}

/** Substitui um cartão (após edição) mantendo a coluna dele. */
export function replaceCard(board: BoardColumn[], updated: Application): BoardColumn[] {
  return moveCard(board, updated.id, updated.status, updated)
}

export function removeCard(board: BoardColumn[], id: string): BoardColumn[] {
  return board.map((c) => ({ ...c, applications: c.applications.filter((a) => a.id !== id) }))
}
