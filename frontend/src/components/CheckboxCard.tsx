import { useId } from 'react'

/** Caixa de seleção com rótulo e descrição opcional, em formato de cartão clicável. */
export function CheckboxCard({ checked, onChange, label, description, tone = 'default' }: {
  checked: boolean
  onChange: (checked: boolean) => void
  label: string
  description?: string | null
  tone?: 'default' | 'warning'
}) {
  const id = useId()
  const active = tone === 'warning' ? 'border-amber-500/70 bg-amber-500/10' : 'border-sky-500/70 bg-sky-500/10'
  return (
    <label
      htmlFor={id}
      className={`flex cursor-pointer items-start gap-3 rounded-lg border p-3 transition-colors ${
        checked ? active : 'border-slate-800 bg-slate-950/40 hover:border-slate-700'
      }`}
    >
      <input
        id={id}
        type="checkbox"
        className="mt-0.5 h-4 w-4 accent-sky-500"
        checked={checked}
        onChange={(e) => onChange(e.target.checked)}
      />
      <span>
        <span className="block text-sm font-medium text-slate-100">{label}</span>
        {description && <span className="block text-xs text-slate-400">{description}</span>}
      </span>
    </label>
  )
}
