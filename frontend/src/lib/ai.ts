import type { ExperienceInput, ExperienceSuggestion, JobInsight } from '../api/types'

const AREA: Record<string, string> = {
  DEVSECOPS: 'DevSecOps',
  APPSEC: 'Segurança de aplicações',
  SRE: 'SRE',
  PLATFORM: 'Platform Engineering',
  DEVOPS: 'DevOps',
  CLOUD: 'Cloud',
  INFRASTRUCTURE: 'Infraestrutura',
  IT_SUPPORT: 'Suporte de TI',
  BACKEND: 'Backend',
  QA: 'Qualidade (QA)',
  DATA: 'Dados',
  SOFTWARE: 'Desenvolvimento de software',
  OTHER_TECH: 'Outra área de tecnologia',
  NON_TECH: 'Fora de tecnologia',
}

const LEVEL: Record<string, string> = {
  INTERN: 'Estágio',
  TRAINEE: 'Trainee',
  JUNIOR: 'Júnior',
  MID: 'Pleno',
  SENIOR: 'Sênior',
  STAFF: 'Staff',
  PRINCIPAL: 'Principal',
  UNKNOWN: 'Não dá para saber',
}

const WORK: Record<JobInsight['workType'], string> = {
  ENGINEERING: 'Engenharia (desenvolver, automatizar)',
  OPERATIONAL: 'Operacional (suporte, chamados, rotinas)',
  MIXED: 'Misto',
  UNKNOWN: 'Não informado',
}

const PROGRAM: Record<JobInsight['programType'], string | null> = {
  NONE: null,
  TRAINEE: 'Programa de trainee',
  INTERNSHIP: 'Estágio',
  APPRENTICE: 'Jovem aprendiz',
  RESEARCH_GRANT: 'Bolsa de pesquisa acadêmica',
}

const GROUP: Record<string, string> = {
  BLACK_BROWN: 'pessoas negras',
  WOMEN: 'mulheres',
  PCD: 'pessoas com deficiência',
  LGBTQIA: 'pessoas LGBTQIA+',
  TRANS: 'pessoas trans',
  INDIGENOUS: 'pessoas indígenas',
  FIFTY_PLUS: 'pessoas 50+',
  REFUGEES: 'pessoas refugiadas',
  NEURODIVERGENT: 'pessoas neurodivergentes',
}

export interface Fact {
  label: string
  value: string
  /** Destaque para o que costuma tirar a vaga do seu caminho. */
  warn?: boolean
}

/** O que a IA concluiu sobre a vaga, em linguagem simples. */
export function insightFacts(ai: JobInsight): Fact[] {
  const facts: Fact[] = [
    { label: 'Área', value: AREA[ai.roleArea] ?? ai.roleArea, warn: !ai.techRole || ai.roleArea === 'IT_SUPPORT' },
    { label: 'Nível real', value: LEVEL[ai.seniority] ?? ai.seniority, warn: ['MID', 'SENIOR', 'STAFF', 'PRINCIPAL'].includes(ai.seniority) },
    { label: 'Tipo de trabalho', value: WORK[ai.workType], warn: ai.workType === 'OPERATIONAL' },
  ]
  if (ai.minYearsExperience != null) {
    facts.push({ label: 'Experiência exigida', value: `${ai.minYearsExperience}+ anos`, warn: ai.minYearsExperience >= 3 })
  }
  const program = PROGRAM[ai.programType]
  if (program) facts.push({ label: 'Programa', value: program, warn: ai.programType !== 'TRAINEE' })
  if (ai.affirmativeKind !== 'NONE' && ai.affirmativeGroups.length > 0) {
    const groups = ai.affirmativeGroups.map((g) => GROUP[g] ?? g).join(', ')
    facts.push({
      label: 'Vaga afirmativa',
      value: `${ai.affirmativeKind === 'EXCLUSIVE' ? 'Exclusiva' : 'Preferencial'} para ${groups}`,
      warn: true,
    })
  }
  return facts
}

/** Sugestão de experiência (datas AAAA-MM) → corpo da API (datas AAAA-MM-DD, dia 1). */
export function toExperienceInput(e: ExperienceSuggestion): ExperienceInput {
  const day = (ym: string | null) => (ym && /^\d{4}-\d{2}$/.test(ym) ? `${ym}-01` : null)
  return {
    company: e.company,
    title: e.title,
    startDate: day(e.startDate),
    endDate: e.currentJob ? null : day(e.endDate),
    currentJob: e.currentJob,
    description: e.description,
  }
}