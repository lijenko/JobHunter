import { describe, expect, it } from 'vitest'
import type { Settings } from '../api/types'
import { sameSettings, toSettings, toggle, validate } from './settings'

const base: Settings = {
  seniorities: ['TRAINEE', 'JUNIOR'],
  includeUnknownSeniority: true,
  workModes: ['REMOTE', 'HYBRID'],
  includeUnknownWorkMode: true,
  onsiteLocations: ['São Paulo'],
  includeMetroRegion: true,
  remoteScope: 'BRAZIL',
  eligibleGroups: ['BLACK_BROWN'],
  tracks: ['DEVOPS', 'BACKEND'],
  hideOperational: false,
  minScore: 60,
  excludedKeywords: [],
  excludedCompanies: [],
}

describe('toggle', () => {
  it('adiciona sem duplicar e remove', () => {
    expect(toggle(['A', 'B'], 'B', true)).toEqual(['A', 'B'])
    expect(toggle(['A'], 'B', true)).toEqual(['A', 'B'])
    expect(toggle(['A', 'B'], 'A', false)).toEqual(['B'])
  })
})

describe('sameSettings', () => {
  it('ignora a ordem das listas', () => {
    expect(sameSettings(base, { ...base, seniorities: ['JUNIOR', 'TRAINEE'] })).toBe(true)
  })
  it('detecta mudanças', () => {
    expect(sameSettings(base, { ...base, minScore: 70 })).toBe(false)
    expect(sameSettings(base, { ...base, eligibleGroups: [] })).toBe(false)
  })
})

describe('toSettings', () => {
  it('remove a versão e copia as listas', () => {
    const view = { ...base, version: 3 }
    const settings = toSettings(view)
    expect('version' in settings).toBe(false)
    settings.seniorities.push('MID')
    expect(view.seniorities).toEqual(['TRAINEE', 'JUNIOR'])
  })
})

describe('validate', () => {
  it('aceita configurações válidas', () => {
    expect(validate(base)).toEqual([])
  })
  it('exige modalidade, área e algum nível', () => {
    const problems = validate({ ...base, workModes: [], tracks: [], seniorities: [], includeUnknownSeniority: false })
    expect(problems).toHaveLength(3)
  })
})
