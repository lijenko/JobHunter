import { describe, expect, it } from 'vitest'
import type { Application, BoardColumn } from '../api/types'
import { fromLocalInput, moveCard, removeCard, toLocalInput } from './applications'

const app = (id: string, status: string): Application => ({
  id,
  jobId: null,
  companyName: 'Nubank',
  jobTitle: 'SRE Jr',
  applyUrl: null,
  status,
  statusLabel: status,
  appliedAt: null,
  salaryExpectation: null,
  negotiatedSalary: null,
  recruiterName: null,
  recruiterContact: null,
  nextStep: null,
  nextStepAt: null,
  notes: null,
  feedback: null,
  jobMatchScore: 80,
  jobStatus: 'OPEN',
  createdAt: '2026-10-01T00:00:00Z',
  updatedAt: '2026-10-01T00:00:00Z',
})

const board: BoardColumn[] = [
  { status: 'SAVED', label: 'Salva', applications: [app('a', 'SAVED'), app('b', 'SAVED')] },
  { status: 'APPLIED', label: 'Candidatura enviada', applications: [] },
]

describe('moveCard', () => {
  it('tira da coluna antiga e põe no topo da nova com o rótulo dela', () => {
    const next = moveCard(board, 'a', 'APPLIED')
    expect(next[0].applications.map((a) => a.id)).toEqual(['b'])
    expect(next[1].applications[0]).toMatchObject({ id: 'a', status: 'APPLIED', statusLabel: 'Candidatura enviada' })
    expect(board[0].applications).toHaveLength(2) // não altera o original
  })
  it('ignora cartão inexistente', () => {
    expect(moveCard(board, 'x', 'APPLIED')).toBe(board)
  })
})

describe('removeCard', () => {
  it('remove de qualquer coluna', () => {
    expect(removeCard(board, 'b')[0].applications.map((a) => a.id)).toEqual(['a'])
  })
})

describe('datetime-local', () => {
  it('ida e volta preservam o instante', () => {
    const iso = '2026-10-20T17:30:00.000Z'
    expect(fromLocalInput(toLocalInput(iso))).toBe(iso)
    expect(toLocalInput(null)).toBe('')
    expect(fromLocalInput('')).toBeNull()
  })
})
