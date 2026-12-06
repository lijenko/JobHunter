import { describe, expect, it } from 'vitest'
import type { JobInsight } from '../api/types'
import { insightFacts, toExperienceInput } from './ai'

const base: JobInsight = {
  techRole: true,
  roleArea: 'BACKEND',
  seniority: 'JUNIOR',
  minYearsExperience: null,
  workType: 'ENGINEERING',
  programType: 'NONE',
  affirmativeKind: 'NONE',
  affirmativeGroups: [],
  requiredSkills: ['Java'],
  niceToHaveSkills: [],
  summary: 'Desenvolver APIs.',
  evidence: [],
  model: 'gpt-4o-mini',
  promptVersion: 'job-1',
}

describe('insightFacts', () => {
  it('vaga de engenharia júnior não tem alertas', () => {
    const facts = insightFacts(base)
    expect(facts.map((f) => f.label)).toEqual(['Área', 'Nível real', 'Tipo de trabalho'])
    expect(facts.some((f) => f.warn)).toBe(false)
  })

  it('destaca suporte, nível acima, anos exigidos, bolsa e afirmativa', () => {
    const facts = insightFacts({
      ...base,
      roleArea: 'IT_SUPPORT',
      seniority: 'MID',
      workType: 'OPERATIONAL',
      minYearsExperience: 3,
      programType: 'RESEARCH_GRANT',
      affirmativeKind: 'PREFERENTIAL',
      affirmativeGroups: ['WOMEN', 'PCD'],
    })
    expect(facts.every((f) => f.warn)).toBe(true)
    expect(facts.find((f) => f.label === 'Vaga afirmativa')?.value).toBe(
      'Preferencial para mulheres, pessoas com deficiência',
    )
    expect(facts.find((f) => f.label === 'Experiência exigida')?.value).toBe('3+ anos')
  })

  it('trainee não é alerta; vaga fora de tecnologia é', () => {
    expect(insightFacts({ ...base, programType: 'TRAINEE' }).find((f) => f.label === 'Programa')?.warn).toBe(false)
    expect(insightFacts({ ...base, techRole: false, roleArea: 'NON_TECH' })[0]).toMatchObject({
      value: 'Fora de tecnologia',
      warn: true,
    })
  })
})

describe('toExperienceInput', () => {
  it('converte AAAA-MM para o primeiro dia e ignora fim em emprego atual', () => {
    expect(
      toExperienceInput({
        company: 'Banco X',
        title: 'Analista',
        startDate: '2022-03',
        endDate: '2023-01',
        currentJob: true,
        description: null,
        evidence: 'x',
      }),
    ).toEqual({ company: 'Banco X', title: 'Analista', startDate: '2022-03-01', endDate: null, currentJob: true, description: null })
    expect(
      toExperienceInput({ company: 'Y', title: 'Z', startDate: 'março 2020', endDate: '2021-12', currentJob: false, description: 'd', evidence: 'e' }),
    ).toMatchObject({ startDate: null, endDate: '2021-12-01' })
  })
})