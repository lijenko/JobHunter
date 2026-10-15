// Tipos espelhando a API do backend (/api/v1/settings, /api/v1/me).

export type Seniority = 'INTERN' | 'TRAINEE' | 'JUNIOR' | 'MID' | 'SENIOR' | 'STAFF' | 'PRINCIPAL'
export type WorkMode = 'REMOTE' | 'HYBRID' | 'ONSITE'
export type RemoteScope = 'BRAZIL' | 'ANYWHERE'
export type AffirmativeGroup =
  | 'BLACK_BROWN'
  | 'WOMEN'
  | 'PCD'
  | 'LGBTQIA'
  | 'TRANS'
  | 'INDIGENOUS'
  | 'FIFTY_PLUS'
  | 'REFUGEES'
  | 'NEURODIVERGENT'
export type CareerTrack =
  | 'DEVSECOPS'
  | 'APPSEC'
  | 'SRE'
  | 'PLATFORM'
  | 'DEVOPS'
  | 'CLOUD'
  | 'INFRASTRUCTURE'
  | 'BACKEND'
  | 'QA'
  | 'DATA'
  | 'SOFTWARE'
  | 'TECH_PROGRAM'
  | 'OTHER_TECH'
  | 'NON_TECH'
  | 'UNKNOWN'

export type FilterRule =
  | 'SCORE'
  | 'SENIORITY'
  | 'WORK_MODE'
  | 'LOCATION'
  | 'AFFIRMATIVE'
  | 'AREA'
  | 'OPERATIONAL'
  | 'KEYWORD'
  | 'COMPANY'

/** Corpo de PUT /api/v1/settings e POST /api/v1/settings/preview. */
export interface Settings {
  seniorities: Seniority[]
  includeUnknownSeniority: boolean
  workModes: WorkMode[]
  includeUnknownWorkMode: boolean
  onsiteLocations: string[]
  includeMetroRegion: boolean
  remoteScope: RemoteScope
  eligibleGroups: AffirmativeGroup[]
  tracks: CareerTrack[]
  hideOperational: boolean
  minScore: number
  excludedKeywords: string[]
  excludedCompanies: string[]
  /** Consentimento explícito para guardar grupos de vagas afirmativas (dado sensível — LGPD). */
  sensitiveDataConsent: boolean
  /** Chat do Telegram deste usuário (vazio: o dono usa o TELEGRAM_CHAT_ID da instância). */
  telegramChatId: string | null
  notificationsEnabled: boolean
}

/** Regras de vagas, como o backend devolve em preferences/defaults. */
export type Preferences = Omit<Settings, 'sensitiveDataConsent' | 'telegramChatId' | 'notificationsEnabled'> & {
  version: number
}

export interface SettingsView {
  preferences: Preferences
  version: number
  updatedAt: string
  sensitiveConsentAt: string | null
  telegramChatId: string | null
  notificationsEnabled: boolean
}

export interface Option<T extends string = string> {
  value: T
  label: string
  description: string | null
}

export interface SettingsOptions {
  seniorities: Option<Seniority>[]
  workModes: Option<WorkMode>[]
  remoteScopes: Option<RemoteScope>[]
  affirmativeGroups: Option<AffirmativeGroup>[]
  tracks: Option<CareerTrack>[]
  defaults: Preferences
}

export interface SettingsPreview {
  evaluatedJobs: number
  currentlyVisible: number
  visible: number
  hidden: number
  hiddenByRule: Partial<Record<FilterRule, number>>
  examples: string[]
}

export interface Me {
  id: string
  email: string
  displayName: string | null
  role: 'OWNER' | 'USER'
  hasPassword: boolean
  googleLinked: boolean
  lastLoginAt: string | null
}
