import { describe, expect, it } from 'vitest'
import { jobDates, salaryLabel, scoreTier, shortDate } from './jobs'

const now = new Date('2026-10-15T15:00:00Z') // 12:00 em Brasília

describe('shortDate', () => {
  it('usa hoje/ontem no fuso de Brasília', () => {
    expect(shortDate('2026-10-15T10:00:00Z', now)).toBe('hoje')
    expect(shortDate('2026-10-14T20:00:00Z', now)).toBe('ontem')
    // 01:00 UTC do dia 15 ainda é dia 14 em Brasília
    expect(shortDate('2026-10-15T01:00:00Z', now)).toBe('ontem')
    expect(shortDate('2026-10-01T12:00:00Z', now)).toBe('01/10')
    expect(shortDate(null, now)).toBeNull()
  })
})

describe('jobDates', () => {
  it('distingue publicada de coletada', () => {
    expect(jobDates({ publishedAt: '2026-10-01T12:00:00Z', firstSeenAt: '2026-10-15T12:00:00Z' }, now)).toBe(
      'publicada 01/10 · coletada hoje',
    )
    expect(jobDates({ publishedAt: null, firstSeenAt: '2026-10-15T12:00:00Z' }, now)).toBe(
      'publicação não informada · coletada hoje',
    )
  })
})

describe('scoreTier', () => {
  it('segue as faixas da especificação', () => {
    expect(scoreTier(95)).toBe('excellent')
    expect(scoreTier(80)).toBe('high')
    expect(scoreTier(79)).toBe('good')
    expect(scoreTier(60)).toBe('partial')
    expect(scoreTier(59)).toBe('low')
    expect(scoreTier(null)).toBe('none')
  })
})

describe('salaryLabel', () => {
  it('prefere a faixa numérica e cai para o texto', () => {
    expect(salaryLabel({ salaryMin: 5000, salaryMax: 7000, salaryInfo: 'x' })).toBe('R$ 5.000–R$ 7.000')
    expect(salaryLabel({ salaryMin: 5000, salaryMax: null, salaryInfo: null })).toBe('R$ 5.000')
    expect(salaryLabel({ salaryMin: null, salaryMax: null, salaryInfo: ' A combinar ' })).toBe('A combinar')
    expect(salaryLabel({ salaryMin: null, salaryMax: null, salaryInfo: null })).toBeNull()
  })
})
