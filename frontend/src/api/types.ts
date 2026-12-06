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
  /** Resumo diário com as melhores vagas novas, no horário escolhido (0–23, Brasília). */
  digestEnabled: boolean
  digestHour: number
}

/** Campos do usuário que não são regras de vagas (canal, consentimento, resumo). */
export type ChannelFields = Pick<
  Settings,
  'sensitiveDataConsent' | 'telegramChatId' | 'notificationsEnabled' | 'digestEnabled' | 'digestHour'
>

/** Regras de vagas, como o backend devolve em preferences/defaults. */
export type Preferences = Omit<Settings, keyof ChannelFields> & {
  version: number
}

export interface SettingsView {
  preferences: Preferences
  version: number
  updatedAt: string
  sensitiveConsentAt: string | null
  telegramChatId: string | null
  notificationsEnabled: boolean
  digestEnabled: boolean
  digestHour: number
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
  /** Aceitou a versão vigente dos termos de uso e da política de privacidade. */
  termsAccepted: boolean
  termsVersion: string
  termsAcceptedAt: string | null
}

// ── Vagas (/api/v1/jobs) ──

export type Visibility = 'VISIBLE' | 'ARCHIVED' | 'DISCARDED' | 'ALL'
export type RadarWindow = 'COLLECTED_TODAY' | 'PUBLISHED_TODAY' | 'WEEK'
export type FeedbackLabel = 'RELEVANT' | 'IRRELEVANT'

export interface Job {
  id: string
  company: string | null
  title: string
  seniority: string | null
  location: string | null
  workMode: string | null
  matchScore: number | null
  devsecopsScore: number | null
  careerTrack: string | null
  opportunityType: string | null
  salaryInfo: string | null
  salaryMin: number | null
  salaryMax: number | null
  contractType: string | null
  contractInfo: string | null
  benefits: string | null
  applyUrl: string
  sourceUrl: string | null
  status: string
  favorite: boolean
  urgent: boolean
  archived: boolean
  discarded: boolean
  hiddenReason: string | null
  firstSeenAt: string
  lastSeenAt: string
  publishedAt: string | null
  closedAt: string | null
  seenAt: string | null
  applyClickedAt: string | null
  /** Faixa estimada por vagas comparáveis (só quando a vaga não divulga salário). */
  salaryEstimate: string | null
}

export interface Page<T> {
  content: T[]
  totalElements: number
  totalPages: number
  number: number
  size: number
}

export interface Criterion {
  key: string
  label: string
  weight: number
  value: number
  points: number
  detail: string
  evidence: string[]
}

export interface Evaluation {
  score: number
  reasons: string[]
  classification: string
  summary: string
  criteria: Criterion[]
  matchedSkills: string[]
  missingSkills: string[]
  transferableSkills: string[]
  detectedTechnologies: string[]
  positives: string[]
  risks: string[]
  uncertainties: string[]
  penalties: string[]
  careerTrack: string
  careerTrackLabel: string
  opportunityType: string
  devsecopsScore: number
}

export interface JobDetail {
  job: Job
  description: string | null
  evaluation: Evaluation
  feedbackLabel: FeedbackLabel | null
  /** Leitura da IA para o conteúdo atual da vaga (nula se ainda não lida). */
  ai: JobInsight | null
  aiEnabled: boolean
  salary: SalaryEstimate
}

export interface FeedbackReason {
  value: string
  label: string
}

// ── Perfil (/api/v1/profile) ──

export type SkillProficiency = 'EXPERIENCED' | 'FAMILIAR' | 'LEARNING'

export interface Skill {
  id: string
  name: string
  proficiency: SkillProficiency | null
  yearsExperience: number | null
  source: string | null
  evidence: string | null
}

export interface Experience {
  id: string
  company: string
  title: string
  startDate: string | null
  endDate: string | null
  currentJob: boolean
  description: string | null
  source: string | null
}

export interface ResumeSummary {
  id: string
  fileName: string
  contentType: string | null
  sizeBytes: number
  textLength: number
  uploadedAt: string
}

export interface Profile {
  id: string
  fullName: string | null
  headline: string | null
  summary: string | null
  careerGoal: string | null
  targetRoles: string[]
  preferredLocations: string[]
  acceptedWorkModes: string | null
  minSalary: number | null
  acceptInternational: boolean
  languages: string | null
  version: number
  updatedAt: string
  skills: Skill[]
  experiences: Experience[]
  resumes: ResumeSummary[]
}

export type ProfileUpdate = Pick<
  Profile,
  | 'fullName'
  | 'headline'
  | 'summary'
  | 'careerGoal'
  | 'targetRoles'
  | 'preferredLocations'
  | 'acceptedWorkModes'
  | 'minSalary'
  | 'acceptInternational'
  | 'languages'
>

export interface SkillInput {
  name: string
  proficiency: SkillProficiency | null
  yearsExperience: number | null
  evidence: string | null
}

export interface ExperienceInput {
  company: string
  title: string
  startDate: string | null
  endDate: string | null
  currentJob: boolean
  description: string | null
}

export interface DetectedSkill {
  name: string
  evidence: string
  alreadyInProfile: boolean
}

export interface ResumeImport {
  resumeId: string
  fileName: string
  textLength: number
  preview: string
  detectedSkills: DetectedSkill[]
}
// ── Candidaturas (/api/v1/applications) ──

export type ApplicationStatus = string

export interface Application {
  id: string
  jobId: string | null
  companyName: string
  jobTitle: string
  applyUrl: string | null
  status: ApplicationStatus
  statusLabel: string
  appliedAt: string | null
  salaryExpectation: number | null
  negotiatedSalary: number | null
  recruiterName: string | null
  recruiterContact: string | null
  nextStep: string | null
  nextStepAt: string | null
  notes: string | null
  feedback: string | null
  jobMatchScore: number | null
  jobStatus: string | null
  createdAt: string
  updatedAt: string
}

export type ApplicationUpdate = Pick<
  Application,
  | 'salaryExpectation'
  | 'negotiatedSalary'
  | 'recruiterName'
  | 'recruiterContact'
  | 'nextStep'
  | 'nextStepAt'
  | 'appliedAt'
  | 'notes'
  | 'feedback'
>

export interface BoardColumn {
  status: ApplicationStatus
  label: string
  applications: Application[]
}

export interface StatusOption {
  status: ApplicationStatus
  label: string
  interview: boolean
  active: boolean
}

export interface ApplicationEvent {
  id: string
  type: string
  fromStatus: ApplicationStatus | null
  toStatus: ApplicationStatus | null
  description: string | null
  occurredAt: string
}
// ── IA (/api/v1/ai, leitura de vagas e currículos) ──

export interface JobInsight {
  techRole: boolean
  roleArea: string
  seniority: string
  minYearsExperience: number | null
  workType: 'ENGINEERING' | 'OPERATIONAL' | 'MIXED' | 'UNKNOWN'
  programType: 'NONE' | 'TRAINEE' | 'INTERNSHIP' | 'APPRENTICE' | 'RESEARCH_GRANT'
  affirmativeKind: 'NONE' | 'EXCLUSIVE' | 'PREFERENTIAL'
  affirmativeGroups: string[]
  requiredSkills: string[]
  niceToHaveSkills: string[]
  summary: string
  evidence: string[]
  model: string | null
  promptVersion: string | null
}

export interface AiUsage {
  enabled: boolean
  model: string
  dailyTokenBudget: number
  tokensToday: number
  inputTokensToday: number
  outputTokensToday: number
  estimatedCostTodayUsd: number
  successesToday: number
  failuresToday: number
}

export interface AiStatus {
  enabled: boolean
  model: string
  analyzedJobs: number
  pendingJobs: number
  /** Só para o dono da instância. */
  usage: AiUsage | null
}

export interface SkillSuggestion {
  name: string
  level: SkillProficiency
  years: number | null
  evidence: string
  alreadyInProfile: boolean
}

export interface ExperienceSuggestion {
  company: string
  title: string
  startDate: string | null
  endDate: string | null
  currentJob: boolean
  description: string | null
  evidence: string
}

export interface ResumeSuggestions {
  resumeId: string
  fileName: string
  headline: string | null
  targetRoles: string[]
  languages: string | null
  skills: SkillSuggestion[]
  experiences: ExperienceSuggestion[]
  discardedWithoutEvidence: number
  model: string | null
  cached: boolean
}
/** Característica que o ranking aprendeu com os 👍/👎 (só vale com 2+ sinais na mesma direção). */
export interface LearnedFeature {
  key: string
  label: string
  relevant: number
  irrelevant: number
  points: number
}

// ── Estimativa salarial (vagas comparáveis com salário divulgado) ──

export interface SalarySource {
  title: string
  company: string | null
  amountMin: number
  amountMax: number
  contractType: string | null
  location: string | null
  url: string | null
  observedAt: string | null
}

export interface SalaryEstimate {
  status: 'DISCLOSED' | 'ESTIMATED' | 'UNAVAILABLE'
  confidence: 'ALTA' | 'MODERADA' | 'BAIXA' | null
  basis: string | null
  sampleSize: number
  marketMin: number | null
  marketMax: number | null
  likelyMin: number | null
  likelyMax: number | null
  suggestedAsk: number | null
  notes: string[]
  sources: SalarySource[]
  unavailableReason: string | null
}
