import { useEffect, useMemo, useState } from 'react'
import { api, ApiError } from '../api/client'
import type { Option, Settings, SettingsOptions, SettingsPreview } from '../api/types'
import { Button } from '../components/Button'
import { Card } from '../components/Card'
import { CheckboxCard } from '../components/CheckboxCard'
import { LearnedCard } from '../components/LearnedCard'
import { TagInput } from '../components/TagInput'
import { Toggle } from '../components/Toggle'
import { RULE_LABELS, TRACK_GROUPS, channelFields, fromView, sameSettings, toSettings, toggle, validate } from '../lib/settings'

type Status = { kind: 'idle' } | { kind: 'saving' } | { kind: 'saved'; message: string } | { kind: 'error'; message: string }

export function SettingsPage() {
  const [options, setOptions] = useState<SettingsOptions | null>(null)
  const [saved, setSaved] = useState<Settings | null>(null)
  const [form, setForm] = useState<Settings | null>(null)
  const [version, setVersion] = useState(0)
  const [preview, setPreview] = useState<SettingsPreview | null>(null)
  const [previewError, setPreviewError] = useState<string | null>(null)
  const [loadError, setLoadError] = useState<string | null>(null)
  const [status, setStatus] = useState<Status>({ kind: 'idle' })

  useEffect(() => {
    Promise.all([api.settingsOptions(), api.settings()])
      .then(([opts, view]) => {
        setOptions(opts)
        const current = fromView(view)
        setSaved(current)
        setForm(current)
        setVersion(view.version)
      })
      .catch((e: unknown) => setLoadError(e instanceof Error ? e.message : 'Falha ao carregar'))
  }, [])

  const problems = useMemo(() => (form ? validate(form) : []), [form])
  const dirty = form && saved ? !sameSettings(form, saved) : false

  // Prévia ao vivo (com espera de 500 ms entre mudanças)
  useEffect(() => {
    if (!form || problems.length) return
    const controller = new AbortController()
    const timer = setTimeout(() => {
      api.previewSettings(form, controller.signal)
        .then((p) => {
          setPreview(p)
          setPreviewError(null)
        })
        .catch((e: unknown) => {
          if (!controller.signal.aborted) setPreviewError(e instanceof Error ? e.message : 'Falha na prévia')
        })
    }, 500)
    return () => {
      clearTimeout(timer)
      controller.abort()
    }
  }, [form, problems.length])

  if (loadError) {
    return <p className="rounded-lg border border-red-900 bg-red-950/40 p-4 text-red-200">Não foi possível carregar: {loadError}</p>
  }
  if (!options || !form) {
    return <p className="text-slate-400">Carregando configurações…</p>
  }

  const update = (patch: Partial<Settings>) => {
    setForm({ ...form, ...patch })
    if (status.kind !== 'saving') setStatus({ kind: 'idle' })
  }

  const save = async () => {
    setStatus({ kind: 'saving' })
    try {
      const view = await api.saveSettings(form)
      const current = fromView(view)
      setSaved(current)
      setForm(current)
      setVersion(view.version)
      setStatus({ kind: 'saved', message: `Configurações salvas (versão ${view.version}). As vagas foram reavaliadas.` })
    } catch (e) {
      setStatus({ kind: 'error', message: e instanceof ApiError ? e.message : 'Falha ao salvar' })
    }
  }

  const label = (list: Option[], value: string) => list.find((o) => o.value === value)

  return (
    <div className="space-y-6 pb-40">
      <div>
        <h1 className="text-2xl font-semibold">Configurações de vagas</h1>
        <p className="mt-1 max-w-3xl text-sm text-slate-400">
          Defina quais vagas você quer ver e receber. Vagas fora destas regras ficam ocultas (com o motivo registrado), não
          geram notificação e voltam sozinhas se você mudar as regras. Favoritas e vagas com candidatura nunca são ocultadas.
        </p>
      </div>

      <Card title="Nível" description="Quais níveis de senioridade aparecem.">
        <div className="grid gap-2 sm:grid-cols-2 lg:grid-cols-4">
          {options.seniorities.map((o) => (
            <CheckboxCard
              key={o.value}
              label={o.label}
              description={o.description}
              checked={form.seniorities.includes(o.value)}
              onChange={(on) => update({ seniorities: toggle(form.seniorities, o.value, on) })}
            />
          ))}
        </div>
        <Toggle
          label="Incluir vagas sem nível informado"
          description="Muitos títulos não dizem o nível (ex.: “Desenvolvedor Java”). O score ainda avalia os requisitos."
          checked={form.includeUnknownSeniority}
          onChange={(v) => update({ includeUnknownSeniority: v })}
        />
      </Card>

      <Card title="Modalidade e local" description="Remoto vale para todo o país; híbrido e presencial só nas cidades escolhidas.">
        <div className="grid gap-2 sm:grid-cols-3">
          {options.workModes.map((o) => (
            <CheckboxCard
              key={o.value}
              label={o.label}
              description={o.description}
              checked={form.workModes.includes(o.value)}
              onChange={(on) => update({ workModes: toggle(form.workModes, o.value, on) })}
            />
          ))}
        </div>
        <div className="mt-4 grid gap-4 lg:grid-cols-2">
          <TagInput
            label="Cidades para híbrido e presencial"
            values={form.onsiteLocations}
            onChange={(v) => update({ onsiteLocations: v })}
            placeholder="Ex.: São Paulo, Campinas (Enter para adicionar)"
          />
          <fieldset>
            <legend className="mb-1 text-sm font-medium text-slate-200">Vagas remotas</legend>
            <div className="grid gap-2 sm:grid-cols-2">
              {options.remoteScopes.map((o) => (
                <label
                  key={o.value}
                  className={`flex cursor-pointer items-start gap-2 rounded-lg border p-3 ${
                    form.remoteScope === o.value ? 'border-sky-500/70 bg-sky-500/10' : 'border-slate-800'
                  }`}
                >
                  <input
                    type="radio"
                    name="remoteScope"
                    className="mt-0.5 accent-sky-500"
                    checked={form.remoteScope === o.value}
                    onChange={() => update({ remoteScope: o.value })}
                  />
                  <span>
                    <span className="block text-sm text-slate-100">{o.label}</span>
                    <span className="block text-xs text-slate-400">{o.description}</span>
                  </span>
                </label>
              ))}
            </div>
          </fieldset>
        </div>
        <div className="mt-2 divide-y divide-slate-800">
          <Toggle
            label="Incluir a região metropolitana de São Paulo"
            description="Barueri, Osasco, Alphaville, ABC, Guarulhos… (quando “São Paulo” está na lista)."
            checked={form.includeMetroRegion}
            onChange={(v) => update({ includeMetroRegion: v })}
          />
          <Toggle
            label="Incluir vagas sem modalidade informada"
            description="O local ainda é verificado: só passam se forem nas suas cidades, no Brasil sem cidade ou remotas."
            checked={form.includeUnknownWorkMode}
            onChange={(v) => update({ includeUnknownWorkMode: v })}
          />
        </div>
      </Card>

      <Card
        title="Vagas afirmativas"
        description={
          <>
            Vagas abertas a todos sempre aparecem. Vagas afirmativas ou exclusivas só aparecem para os grupos dos quais você
            faz parte. Quando a vaga combina grupos com “mulheres” (ex.: “mulheres negras”), é preciso fazer parte de todos;
            nas demais combinações (ex.: “pessoas negras e PCD”) basta um.
          </>
        }
      >
        <Toggle
          label="Autorizo guardar de quais grupos faço parte"
          description="É um dado pessoal sensível (LGPD): é opcional, usado só para filtrar vagas afirmativas e você pode revogar a qualquer momento — ao revogar, os grupos são apagados."
          checked={form.sensitiveDataConsent}
          onChange={(v) => update({ sensitiveDataConsent: v, eligibleGroups: v ? form.eligibleGroups : [] })}
        />
        {form.sensitiveDataConsent ? (
          <>
            <p className="mt-3 mb-3 text-sm font-medium text-slate-200">Faço parte de:</p>
            <div className="grid gap-2 sm:grid-cols-2 lg:grid-cols-3">
              {options.affirmativeGroups.map((o) => (
                <CheckboxCard
                  key={o.value}
                  label={o.label}
                  checked={form.eligibleGroups.includes(o.value)}
                  onChange={(on) => update({ eligibleGroups: toggle(form.eligibleGroups, o.value, on) })}
                />
              ))}
            </div>
          </>
        ) : (
          <p className="mt-2 text-sm text-slate-400">
            Sem essa autorização, vagas exclusivas para algum grupo ficam ocultas; vagas abertas a todos aparecem normalmente.
          </p>
        )}
      </Card>

      <Card
        title="Áreas"
        description="Trilhas profissionais aceitas. O percentual indica o alinhamento ao objetivo DevSecOps."
        actions={
          <div className="flex gap-2">
            <Button variant="ghost" onClick={() => update({ tracks: options.tracks.map((t) => t.value).filter((t) => t !== 'NON_TECH') })}>
              Todas de tecnologia
            </Button>
            <Button variant="ghost" onClick={() => update({ tracks: [] })}>
              Limpar
            </Button>
          </div>
        }
      >
        <div className="space-y-4">
          {TRACK_GROUPS.map((group) => (
            <div key={group.title}>
              <p className="mb-2 text-xs font-semibold tracking-wide text-slate-400 uppercase">{group.title}</p>
              <div className="grid gap-2 sm:grid-cols-2 lg:grid-cols-3">
                {group.tracks.map((track) => {
                  const o = label(options.tracks, track)
                  return (
                    <CheckboxCard
                      key={track}
                      label={o?.label ?? track}
                      description={o?.description}
                      tone={track === 'NON_TECH' ? 'warning' : 'default'}
                      checked={form.tracks.includes(track)}
                      onChange={(on) => update({ tracks: toggle(form.tracks, track, on) })}
                    />
                  )
                })}
              </div>
            </div>
          ))}
        </div>
        <Toggle
          label="Esconder vagas operacionais"
          description="Predominantemente suporte N1/N2, chamados, plantão e rotinas — fora da trajetória de engenharia."
          checked={form.hideOperational}
          onChange={(v) => update({ hideOperational: v })}
        />
      </Card>

      <Card title="Score e exclusões">
        <label className="block">
          <span className="flex items-center justify-between text-sm font-medium text-slate-200">
            Score mínimo de compatibilidade
            <span className="rounded bg-slate-800 px-2 py-0.5 text-sky-300">{form.minScore}</span>
          </span>
          <input
            type="range"
            min={0}
            max={100}
            step={5}
            value={form.minScore}
            onChange={(e) => update({ minScore: Number(e.target.value) })}
            className="mt-2 w-full accent-sky-500"
          />
          <span className="block text-xs text-slate-400">60–69 parcial · 70–79 boa · 80–89 alta prioridade · 90+ excelente</span>
        </label>
        <div className="mt-4 grid gap-4 lg:grid-cols-2">
          <TagInput
            label="Termos que escondem a vaga (no título)"
            values={form.excludedKeywords}
            onChange={(v) => update({ excludedKeywords: v })}
            placeholder="Ex.: PHP, vendas, call center"
            max={100}
          />
          <TagInput
            label="Empresas que nunca devem aparecer"
            values={form.excludedCompanies}
            onChange={(v) => update({ excludedCompanies: v })}
            placeholder="Nome da empresa"
            max={100}
          />
        </div>
      </Card>

      <Card title="Notificações" description="Alertas no Telegram para vagas novas visíveis com as suas regras.">
        <Toggle
          label="Receber notificações"
          checked={form.notificationsEnabled}
          onChange={(v) => update({ notificationsEnabled: v })}
        />
        <label className="mt-2 block">
          <span className="mb-1 block text-sm font-medium text-slate-200">Chat do Telegram</span>
          <input
            value={form.telegramChatId ?? ''}
            onChange={(e) => update({ telegramChatId: e.target.value.trim() || null })}
            placeholder="ID do chat (fale com o bot e use o /start para obtê-lo)"
            className="w-full rounded-lg border border-slate-800 bg-slate-950/40 px-3 py-2 text-sm text-slate-100 placeholder:text-slate-500 focus:border-sky-500 focus:outline-none"
          />
          <span className="mt-1 block text-xs text-slate-400">
            Vazio: o administrador da instância usa o chat configurado no servidor (TELEGRAM_CHAT_ID).
          </span>
        </label>
        <div className="mt-4 border-t border-slate-800 pt-4">
          <Toggle
            label="Resumo diário"
            description="Uma mensagem por dia com as 5 melhores vagas novas que você ainda não abriu — no Telegram ou, sem Telegram, por e-mail (quando o servidor tem e-mail configurado)."
            checked={form.digestEnabled}
            onChange={(v) => update({ digestEnabled: v })}
          />
          <label className="mt-2 flex items-center gap-2 text-sm text-slate-300">
            Horário (Brasília)
            <select
              value={form.digestHour}
              disabled={!form.digestEnabled}
              onChange={(e) => update({ digestHour: Number(e.target.value) })}
              className="rounded-lg border border-slate-800 bg-slate-950/40 px-2 py-1 text-sm text-slate-100 disabled:opacity-50"
            >
              {Array.from({ length: 24 }, (_, h) => (
                <option key={h} value={h}>
                  {String(h).padStart(2, '0')}:00
                </option>
              ))}
            </select>
          </label>
        </div>
      </Card>

      <LearnedCard />

      <footer className="fixed inset-x-0 bottom-0 border-t border-slate-800 bg-slate-950/95 backdrop-blur">
        <div className="mx-auto flex max-w-6xl flex-wrap items-center justify-between gap-4 px-4 py-3">
          <div className="min-w-0 flex-1 text-sm">
            {problems.length > 0 ? (
              <p className="text-amber-300">{problems[0]}</p>
            ) : previewError ? (
              <p className="text-red-300">Prévia indisponível: {previewError}</p>
            ) : preview ? (
              <>
                <p className="text-slate-200">
                  Com estas regras: <strong className="text-sky-300">{preview.visible}</strong> de {preview.evaluatedJobs} vagas
                  visíveis <span className="text-slate-400">(hoje {preview.currentlyVisible})</span>
                </p>
                <p className="mt-1 flex flex-wrap gap-1 text-xs text-slate-400">
                  {Object.entries(preview.hiddenByRule)
                    .sort(([, a], [, b]) => (b ?? 0) - (a ?? 0))
                    .map(([rule, count]) => (
                      <span key={rule} className="rounded-full bg-slate-800 px-2 py-0.5">
                        {RULE_LABELS[rule as keyof typeof RULE_LABELS]}: {count}
                      </span>
                    ))}
                </p>
              </>
            ) : (
              <p className="text-slate-400">Calculando prévia…</p>
            )}
            {status.kind === 'saved' && <p className="mt-1 text-emerald-300">{status.message}</p>}
            {status.kind === 'error' && <p className="mt-1 text-red-300">{status.message}</p>}
          </div>
          <div className="flex gap-2">
            <Button
              variant="ghost"
              onClick={() => update(toSettings(options.defaults, channelFields(form)))}
            >
              Restaurar padrão
            </Button>
            <Button variant="secondary" disabled={!dirty} onClick={() => saved && setForm(saved)}>
              Desfazer
            </Button>
            <Button disabled={!dirty || problems.length > 0 || status.kind === 'saving'} onClick={save}>
              {status.kind === 'saving' ? 'Salvando…' : `Salvar${version ? ` (v${version + 1})` : ''}`}
            </Button>
          </div>
        </div>
      </footer>
    </div>
  )
}
