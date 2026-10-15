import { useEffect, useState, type FormEvent } from 'react'
import { api } from '../api/client'
import type { Experience, ExperienceInput, Profile, ProfileUpdate, ResumeImport, SkillProficiency } from '../api/types'
import { Button } from '../components/Button'
import { Card } from '../components/Card'
import { TagInput } from '../components/TagInput'

const PROFICIENCY: { value: SkillProficiency; label: string; hint: string }[] = [
  { value: 'EXPERIENCED', label: 'Experiência comprovada', hint: 'Usou profissionalmente' },
  { value: 'FAMILIAR', label: 'Familiar', hint: 'Estudos, projetos pessoais ou uso pontual' },
  { value: 'LEARNING', label: 'Aprendendo', hint: 'Ainda estudando' },
]

const input =
  'w-full rounded-lg border border-slate-800 bg-slate-950/40 px-3 py-2 text-sm text-slate-100 placeholder:text-slate-500 focus:border-sky-500 focus:outline-none'

function toUpdate(p: Profile): ProfileUpdate {
  return {
    fullName: p.fullName,
    headline: p.headline,
    summary: p.summary,
    careerGoal: p.careerGoal,
    targetRoles: p.targetRoles,
    preferredLocations: p.preferredLocations,
    acceptedWorkModes: p.acceptedWorkModes,
    minSalary: p.minSalary,
    acceptInternational: p.acceptInternational,
    languages: p.languages,
  }
}

/** Perfil profissional: é a base da nota de cada vaga. Mudanças reavaliam as vagas automaticamente. */
export function ProfilePage() {
  const [profile, setProfile] = useState<Profile | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [notice, setNotice] = useState<string | null>(null)

  const reload = () => api.profile().then(setProfile).catch((e: Error) => setError(e.message))
  useEffect(() => {
    void reload()
  }, [])

  const run = async (action: () => Promise<unknown>, message: string) => {
    setError(null)
    try {
      await action()
      await reload()
      setNotice(message)
      setTimeout(() => setNotice(null), 4000)
    } catch (e) {
      setError((e as Error).message)
    }
  }

  if (!profile) return <p className="text-slate-400">{error ?? 'Carregando…'}</p>

  return (
    <div className="space-y-5 pb-10">
      <header>
        <h1 className="text-xl font-semibold">Meu perfil</h1>
        <p className="text-sm text-slate-400">
          A nota de cada vaga compara a vaga com o que está aqui. Só entra o que você confirmar — nada é presumido.
          Versão {profile.version}.
        </p>
        {notice && <p className="mt-2 text-sm text-emerald-300">{notice} As vagas estão sendo reavaliadas.</p>}
        {error && <p className="mt-2 text-sm text-red-300">{error}</p>}
      </header>

      <BasicInfo profile={profile} onSave={(u) => run(() => api.saveProfile(u), 'Perfil salvo.')} />
      <ResumeSection profile={profile} run={run} />
      <SkillsSection profile={profile} run={run} />
      <ExperienceSection profile={profile} run={run} />
    </div>
  )
}

type Run = (action: () => Promise<unknown>, message: string) => Promise<void>

function BasicInfo({ profile, onSave }: { profile: Profile; onSave: (u: ProfileUpdate) => void }) {
  const [form, setForm] = useState<ProfileUpdate>(toUpdate(profile))
  useEffect(() => setForm(toUpdate(profile)), [profile])
  const set = (patch: Partial<ProfileUpdate>) => setForm((f) => ({ ...f, ...patch }))
  const text = (key: keyof ProfileUpdate) => (form[key] as string | null) ?? ''

  return (
    <Card
      title="Sobre você"
      description="Objetivo e cargos-alvo pesam no alinhamento de carreira."
      actions={<Button onClick={() => onSave(form)}>Salvar</Button>}
    >
      <div className="grid gap-4 md:grid-cols-2">
        <label className="block text-sm">
          <span className="mb-1 block text-slate-300">Nome</span>
          <input className={input} value={text('fullName')} onChange={(e) => set({ fullName: e.target.value || null })} />
        </label>
        <label className="block text-sm">
          <span className="mb-1 block text-slate-300">Título profissional</span>
          <input
            className={input}
            value={text('headline')}
            placeholder="Ex.: Desenvolvedor backend Java"
            onChange={(e) => set({ headline: e.target.value || null })}
          />
        </label>
        <label className="block text-sm md:col-span-2">
          <span className="mb-1 block text-slate-300">Objetivo de carreira</span>
          <textarea
            className={`${input} min-h-20`}
            value={text('careerGoal')}
            placeholder="Ex.: evoluir de backend para DevSecOps"
            onChange={(e) => set({ careerGoal: e.target.value || null })}
          />
        </label>
        <label className="block text-sm md:col-span-2">
          <span className="mb-1 block text-slate-300">Resumo</span>
          <textarea
            className={`${input} min-h-24`}
            value={text('summary')}
            onChange={(e) => set({ summary: e.target.value || null })}
          />
        </label>
        <TagInput label="Cargos desejados" values={form.targetRoles} onChange={(v) => set({ targetRoles: v })} placeholder="Ex.: SRE" max={60} />
        <TagInput
          label="Locais preferidos"
          values={form.preferredLocations}
          onChange={(v) => set({ preferredLocations: v })}
          placeholder="Ex.: São Paulo"
          max={30}
        />
        <label className="block text-sm">
          <span className="mb-1 block text-slate-300">Idiomas</span>
          <input
            className={input}
            value={text('languages')}
            placeholder="Ex.: Inglês intermediário"
            onChange={(e) => set({ languages: e.target.value || null })}
          />
        </label>
        <label className="block text-sm">
          <span className="mb-1 block text-slate-300">Pretensão mínima (R$/mês)</span>
          <input
            className={input}
            type="number"
            min={0}
            value={form.minSalary ?? ''}
            onChange={(e) => set({ minSalary: e.target.value ? Number(e.target.value) : null })}
          />
        </label>
      </div>
    </Card>
  )
}

function ResumeSection({ profile, run }: { profile: Profile; run: Run }) {
  const [result, setResult] = useState<ResumeImport | null>(null)
  const [picked, setPicked] = useState<string[]>([])
  const [proficiency, setProficiency] = useState<SkillProficiency>('FAMILIAR')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const upload = async (file: File | undefined) => {
    if (!file) return
    setBusy(true)
    setError(null)
    try {
      const r = await api.importResume(file)
      setResult(r)
      setPicked(r.detectedSkills.filter((s) => !s.alreadyInProfile).map((s) => s.name))
    } catch (e) {
      setError((e as Error).message)
    } finally {
      setBusy(false)
    }
  }

  return (
    <Card
      title="Currículo"
      description="Envie PDF, DOCX ou TXT (até 10 MB). As tecnologias encontradas aparecem com o trecho de onde vieram; só entram no perfil as que você confirmar."
    >
      <input
        type="file"
        accept=".pdf,.docx,.txt"
        disabled={busy}
        onChange={(e) => void upload(e.target.files?.[0])}
        className="text-sm text-slate-300 file:mr-3 file:rounded-lg file:border-0 file:bg-slate-800 file:px-3 file:py-2 file:text-slate-200"
      />
      {busy && <p className="mt-2 text-sm text-slate-400">Lendo o arquivo…</p>}
      {error && <p className="mt-2 text-sm text-red-300">{error}</p>}

      {result && (
        <div className="mt-4 rounded-lg border border-slate-800 p-4">
          <p className="text-sm text-slate-300">
            {result.fileName}: {result.detectedSkills.length} tecnologias encontradas. Marque as que você realmente usa.
          </p>
          <ul className="mt-3 grid gap-2 md:grid-cols-2">
            {result.detectedSkills.map((s) => (
              <li key={s.name}>
                <label className="flex items-start gap-2 text-sm">
                  <input
                    type="checkbox"
                    disabled={s.alreadyInProfile}
                    checked={s.alreadyInProfile || picked.includes(s.name)}
                    onChange={(e) =>
                      setPicked((p) => (e.target.checked ? [...p, s.name] : p.filter((n) => n !== s.name)))
                    }
                    className="mt-1"
                  />
                  <span>
                    <span className="text-slate-100">{s.name}</span>
                    {s.alreadyInProfile && <span className="ml-1 text-xs text-slate-500">(já no perfil)</span>}
                    <span className="block truncate text-xs text-slate-500" title={s.evidence}>
                      “{s.evidence}”
                    </span>
                  </span>
                </label>
              </li>
            ))}
          </ul>
          <div className="mt-4 flex flex-wrap items-center gap-2">
            <select
              value={proficiency}
              onChange={(e) => setProficiency(e.target.value as SkillProficiency)}
              className="rounded-lg border border-slate-800 bg-slate-950/40 px-2 py-2 text-sm"
              aria-label="Nível das selecionadas"
            >
              {PROFICIENCY.map((p) => (
                <option key={p.value} value={p.value}>
                  {p.label}
                </option>
              ))}
            </select>
            <Button
              disabled={picked.length === 0}
              onClick={() =>
                run(() => api.addSkills(picked, proficiency, 'RESUME'), `${picked.length} competências adicionadas.`).then(() =>
                  setResult(null),
                )
              }
            >
              Adicionar {picked.length} ao perfil
            </Button>
            <Button variant="ghost" onClick={() => setResult(null)}>
              Cancelar
            </Button>
          </div>
        </div>
      )}

      {profile.resumes.length > 0 && (
        <ul className="mt-4 space-y-1 text-sm text-slate-400">
          {profile.resumes.map((r) => (
            <li key={r.id} className="flex items-center justify-between gap-2">
              <span>
                {r.fileName} · {new Date(r.uploadedAt).toLocaleDateString('pt-BR')}
              </span>
              <button
                type="button"
                className="text-xs text-slate-500 hover:text-red-300"
                onClick={() => run(() => api.deleteResume(r.id), 'Currículo removido.')}
              >
                Remover
              </button>
            </li>
          ))}
        </ul>
      )}
    </Card>
  )
}

function SkillsSection({ profile, run }: { profile: Profile; run: Run }) {
  const [name, setName] = useState('')
  const [level, setLevel] = useState<SkillProficiency>('FAMILIAR')

  const add = (e: FormEvent) => {
    e.preventDefault()
    if (!name.trim()) return
    void run(() => api.addSkill({ name: name.trim(), proficiency: level, yearsExperience: null, evidence: null }), 'Competência adicionada.')
    setName('')
  }

  const sorted = [...profile.skills].sort(
    (a, b) =>
      PROFICIENCY.findIndex((p) => p.value === a.proficiency) - PROFICIENCY.findIndex((p) => p.value === b.proficiency) ||
      a.name.localeCompare(b.name),
  )

  return (
    <Card
      title={`Competências (${profile.skills.length})`}
      description="“Experiência comprovada” vale mais que “familiar”. Seja honesto: a nota fica mais útil."
    >
      <form onSubmit={add} className="mb-4 flex flex-wrap gap-2">
        <input className={`${input} w-56`} value={name} onChange={(e) => setName(e.target.value)} placeholder="Ex.: Kubernetes" />
        <select
          value={level}
          onChange={(e) => setLevel(e.target.value as SkillProficiency)}
          className="rounded-lg border border-slate-800 bg-slate-950/40 px-2 py-2 text-sm"
        >
          {PROFICIENCY.map((p) => (
            <option key={p.value} value={p.value} title={p.hint}>
              {p.label}
            </option>
          ))}
        </select>
        <Button type="submit">Adicionar</Button>
      </form>
      <ul className="divide-y divide-slate-800">
        {sorted.map((s) => (
          <li key={s.id} className="flex flex-wrap items-center justify-between gap-2 py-2">
            <span className="text-sm text-slate-100">
              {s.name}
              {s.source && s.source !== 'MANUAL' && <span className="ml-2 text-xs text-slate-500">via {s.source.toLowerCase()}</span>}
            </span>
            <span className="flex items-center gap-2">
              <select
                value={s.proficiency ?? 'FAMILIAR'}
                aria-label={`Nível em ${s.name}`}
                onChange={(e) =>
                  run(
                    () =>
                      api.updateSkill(s.id, {
                        name: s.name,
                        proficiency: e.target.value as SkillProficiency,
                        yearsExperience: s.yearsExperience,
                        evidence: s.evidence,
                      }),
                    'Nível atualizado.',
                  )
                }
                className="rounded-md border border-slate-800 bg-slate-950/40 px-2 py-1 text-xs"
              >
                {PROFICIENCY.map((p) => (
                  <option key={p.value} value={p.value}>
                    {p.label}
                  </option>
                ))}
              </select>
              <button
                type="button"
                aria-label={`Remover ${s.name}`}
                className="text-xs text-slate-500 hover:text-red-300"
                onClick={() => run(() => api.deleteSkill(s.id), 'Competência removida.')}
              >
                Remover
              </button>
            </span>
          </li>
        ))}
      </ul>
    </Card>
  )
}

const EMPTY_EXPERIENCE: ExperienceInput = {
  company: '',
  title: '',
  startDate: null,
  endDate: null,
  currentJob: false,
  description: null,
}

function ExperienceSection({ profile, run }: { profile: Profile; run: Run }) {
  const [editing, setEditing] = useState<{ id: string | null; form: ExperienceInput } | null>(null)

  const edit = (e: Experience) =>
    setEditing({
      id: e.id,
      form: {
        company: e.company,
        title: e.title,
        startDate: e.startDate,
        endDate: e.endDate,
        currentJob: e.currentJob,
        description: e.description,
      },
    })

  const save = (ev: FormEvent) => {
    ev.preventDefault()
    if (!editing) return
    void run(() => api.saveExperience(editing.id, editing.form), 'Experiência salva.').then(() => setEditing(null))
  }

  const set = (patch: Partial<ExperienceInput>) => editing && setEditing({ ...editing, form: { ...editing.form, ...patch } })

  return (
    <Card
      title="Experiências"
      description="Descreva o que você fez de fato (tecnologias e responsabilidades): é a evidência da experiência."
      actions={
        !editing && (
          <Button variant="secondary" onClick={() => setEditing({ id: null, form: EMPTY_EXPERIENCE })}>
            Adicionar
          </Button>
        )
      }
    >
      {editing && (
        <form onSubmit={save} className="mb-4 grid gap-3 rounded-lg border border-slate-800 p-4 md:grid-cols-2">
          <input className={input} required placeholder="Empresa" value={editing.form.company} onChange={(e) => set({ company: e.target.value })} />
          <input className={input} required placeholder="Cargo" value={editing.form.title} onChange={(e) => set({ title: e.target.value })} />
          <label className="text-sm text-slate-300">
            Início
            <input
              className={input}
              type="date"
              value={editing.form.startDate ?? ''}
              onChange={(e) => set({ startDate: e.target.value || null })}
            />
          </label>
          <label className="text-sm text-slate-300">
            Fim
            <input
              className={input}
              type="date"
              disabled={editing.form.currentJob}
              value={editing.form.endDate ?? ''}
              onChange={(e) => set({ endDate: e.target.value || null })}
            />
          </label>
          <label className="flex items-center gap-2 text-sm text-slate-300 md:col-span-2">
            <input
              type="checkbox"
              checked={editing.form.currentJob}
              onChange={(e) => set({ currentJob: e.target.checked, endDate: e.target.checked ? null : editing.form.endDate })}
            />
            Trabalho atual
          </label>
          <textarea
            className={`${input} min-h-28 md:col-span-2`}
            placeholder="O que você fez, com quais tecnologias"
            value={editing.form.description ?? ''}
            onChange={(e) => set({ description: e.target.value || null })}
          />
          <div className="flex gap-2 md:col-span-2">
            <Button type="submit">Salvar</Button>
            <Button variant="ghost" onClick={() => setEditing(null)}>
              Cancelar
            </Button>
          </div>
        </form>
      )}
      {profile.experiences.length === 0 && !editing && <p className="text-sm text-slate-500">Nenhuma experiência cadastrada.</p>}
      <ul className="space-y-3">
        {profile.experiences.map((e) => (
          <li key={e.id} className="rounded-lg border border-slate-800 p-3">
            <div className="flex flex-wrap items-start justify-between gap-2">
              <div>
                <p className="font-medium text-slate-100">
                  {e.title} · <span className="text-slate-300">{e.company}</span>
                </p>
                <p className="text-xs text-slate-500">
                  {e.startDate ?? '?'} – {e.currentJob ? 'atual' : (e.endDate ?? '?')}
                </p>
              </div>
              <span className="flex gap-3 text-xs">
                <button type="button" className="text-slate-400 hover:text-white" onClick={() => edit(e)}>
                  Editar
                </button>
                <button
                  type="button"
                  className="text-slate-500 hover:text-red-300"
                  onClick={() => run(() => api.deleteExperience(e.id), 'Experiência removida.')}
                >
                  Remover
                </button>
              </span>
            </div>
            {e.description && <p className="mt-2 whitespace-pre-wrap text-sm text-slate-400">{e.description}</p>}
          </li>
        ))}
      </ul>
    </Card>
  )
}
