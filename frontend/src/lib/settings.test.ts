import { describe, expect, it } from 'vitest'
import type { Settings, SettingsView } from '../api/types'
import { fromView, sameSettings, toSettings, toggle, validate } from './settings'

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
  sensitiveDataConsent: true,
  telegramChatId: null,
  notificationsEnabled: true,
  digestEnabled: true,
  digestHour: 7,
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
    expect(sameSettings(base, { ...base, telegramChatId: '123' })).toBe(false)
  })
})

describe('toSettings / fromView', () => {
  it('remove a versão e copia as listas', () => {
    const { sensitiveDataConsent: _a, telegramChatId: _b, notificationsEnabled: _c, digestEnabled: _d, digestHour: _e, ...rules } = base
    const prefs = { ...rules, version: 3 }
    const settings = toSettings(prefs)
    expect('version' in settings).toBe(false)
    expect(settings.sensitiveDataConsent).toBe(false)
    expect(settings.digestEnabled).toBe(false)
    expect(settings.digestHour).toBe(8)
    settings.seniorities.push('MID')
    expect(prefs.seniorities).toEqual(['TRAINEE', 'JUNIOR'])
  })
  it('consentimento vem da data registrada pelo backend', () => {
    const { sensitiveDataConsent: _a, telegramChatId: _b, notificationsEnabled: _c, digestEnabled: _d, digestHour: _e, ...rules } = base
    const view: SettingsView = {
      preferences: { ...rules, version: 2 }, version: 2, updatedAt: '2026-10-15T00:00:00Z',
      sensitiveConsentAt: '2026-10-15T00:00:00Z', telegramChatId: '42', notificationsEnabled: false,
      digestEnabled: true, digestHour: 7,
    }
    const settings = fromView(view)
    expect(settings.sensitiveDataConsent).toBe(true)
    expect(settings.telegramChatId).toBe('42')
    expect(settings.notificationsEnabled).toBe(false)
    expect(settings.digestEnabled).toBe(true)
    expect(settings.digestHour).toBe(7)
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
  it('grupos afirmativos exigem consentimento', () => {
    expect(validate({ ...base, sensitiveDataConsent: false })).toHaveLength(1)
    expect(validate({ ...base, sensitiveDataConsent: false, eligibleGroups: [] })).toEqual([])
  })
})