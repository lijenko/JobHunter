import type { CareerTrack, ChannelFields, FilterRule, Preferences, Settings, SettingsView } from '../api/types'

/** Corpo aceito pela API a partir do que o backend devolveu (regras + canal + consentimento + resumo). */
export function fromView(view: SettingsView): Settings {
  return toSettings(view.preferences, channelFields(view))
}

/** Campos do usuário (canal, consentimento, resumo) de uma view ou de um formulário. */
export function channelFields(source: SettingsView | Settings): ChannelFields {
  return {
    sensitiveDataConsent:
      'sensitiveConsentAt' in source ? source.sensitiveConsentAt != null : source.sensitiveDataConsent,
    telegramChatId: source.telegramChatId,
    notificationsEnabled: source.notificationsEnabled,
    digestEnabled: source.digestEnabled ?? false,
    digestHour: source.digestHour ?? 8,
  }
}

/** Remove a versão e mantém só os campos editáveis (o corpo aceito pela API). */
export function toSettings(
  source: Preferences | Settings,
  extra: ChannelFields = 'telegramChatId' in source
    ? channelFields(source)
    : { sensitiveDataConsent: false, telegramChatId: null, notificationsEnabled: true, digestEnabled: false, digestHour: 8 },
): Settings {
  return {
    seniorities: [...source.seniorities],
    includeUnknownSeniority: source.includeUnknownSeniority,
    workModes: [...source.workModes],
    includeUnknownWorkMode: source.includeUnknownWorkMode,
    onsiteLocations: [...source.onsiteLocations],
    includeMetroRegion: source.includeMetroRegion,
    remoteScope: source.remoteScope,
    eligibleGroups: [...source.eligibleGroups],
    tracks: [...source.tracks],
    hideOperational: source.hideOperational,
    minScore: source.minScore,
    excludedKeywords: [...source.excludedKeywords],
    excludedCompanies: [...source.excludedCompanies],
    sensitiveDataConsent: extra.sensitiveDataConsent,
    telegramChatId: extra.telegramChatId,
    notificationsEnabled: extra.notificationsEnabled,
    digestEnabled: extra.digestEnabled,
    digestHour: extra.digestHour,
  }
}

/** Liga/desliga um item numa lista sem duplicar. */
export function toggle<T>(list: readonly T[], item: T, on: boolean): T[] {
  const without = list.filter((x) => x !== item)
  return on ? [...without, item] : without
}

/** Compara configurações ignorando a ordem das listas. */
export function sameSettings(a: Settings, b: Settings): boolean {
  const norm = (s: Settings) =>
    JSON.stringify(
      Object.fromEntries(
        Object.entries(s)
          .sort(([x], [y]) => x.localeCompare(y))
          .map(([k, v]) => [k, Array.isArray(v) ? [...v].map(String).sort() : v]),
      ),
    )
  return norm(a) === norm(b)
}

/** Primeiros problemas que impedem salvar (o backend valida de novo). */
export function validate(s: Settings): string[] {
  const problems: string[] = []
  if (s.seniorities.length === 0 && !s.includeUnknownSeniority) {
    problems.push('Selecione ao menos um nível (ou aceite vagas sem nível informado).')
  }
  if (s.workModes.length === 0) problems.push('Selecione ao menos uma modalidade de trabalho.')
  if (s.tracks.length === 0) problems.push('Selecione ao menos uma área.')
  if (s.minScore < 0 || s.minScore > 100) problems.push('O score mínimo vai de 0 a 100.')
  if (s.eligibleGroups.length > 0 && !s.sensitiveDataConsent) {
    problems.push('Para marcar grupos de vagas afirmativas, autorize o armazenamento desse dado sensível.')
  }
  return problems
}

export const RULE_LABELS: Record<FilterRule, string> = {
  SCORE: 'Score abaixo do mínimo',
  SENIORITY: 'Nível',
  WORK_MODE: 'Modalidade',
  LOCATION: 'Local',
  AFFIRMATIVE: 'Vaga afirmativa',
  AREA: 'Área',
  OPERATIONAL: 'Operacional',
  KEYWORD: 'Termo excluído',
  COMPANY: 'Empresa excluída',
}

/** Agrupamento das áreas na tela. */
export const TRACK_GROUPS: { title: string; tracks: CareerTrack[] }[] = [
  { title: 'Rumo a DevSecOps', tracks: ['DEVSECOPS', 'APPSEC', 'SRE', 'PLATFORM', 'DEVOPS', 'CLOUD'] },
  { title: 'Engenharia', tracks: ['BACKEND', 'SOFTWARE', 'INFRASTRUCTURE', 'QA', 'DATA'] },
  { title: 'Outras', tracks: ['TECH_PROGRAM', 'OTHER_TECH', 'UNKNOWN', 'NON_TECH'] },
]
