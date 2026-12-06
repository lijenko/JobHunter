import { useId, useState, type KeyboardEvent } from 'react'

/** Lista de termos editável: Enter ou vírgula adiciona; × remove. */
export function TagInput({ label, values, onChange, placeholder, max = 30 }: {
  label: string
  values: string[]
  onChange: (values: string[]) => void
  placeholder?: string
  max?: number
}) {
  const id = useId()
  const [draft, setDraft] = useState('')

  const add = () => {
    const value = draft.trim()
    if (!value) return
    if (!values.some((v) => v.toLowerCase() === value.toLowerCase()) && values.length < max) {
      onChange([...values, value])
    }
    setDraft('')
  }

  const onKeyDown = (e: KeyboardEvent<HTMLInputElement>) => {
    if (e.key === 'Enter' || e.key === ',') {
      e.preventDefault()
      add()
    } else if (e.key === 'Backspace' && !draft && values.length) {
      onChange(values.slice(0, -1))
    }
  }

  return (
    <div>
      <label htmlFor={id} className="mb-1 block text-sm font-medium text-slate-200">
        {label}
      </label>
      <div className="flex flex-wrap items-center gap-2 rounded-lg border border-slate-800 bg-slate-950/40 p-2 focus-within:border-sky-500">
        {values.map((value) => (
          <span key={value} className="flex items-center gap-1 rounded-full bg-slate-800 px-3 py-1 text-xs text-slate-100">
            {value}
            <button
              type="button"
              aria-label={`Remover ${value}`}
              className="text-slate-400 hover:text-red-400"
              onClick={() => onChange(values.filter((v) => v !== value))}
            >
              ×
            </button>
          </span>
        ))}
        <input
          id={id}
          value={draft}
          onChange={(e) => setDraft(e.target.value)}
          onKeyDown={onKeyDown}
          onBlur={add}
          placeholder={values.length >= max ? `Limite de ${max}` : placeholder}
          disabled={values.length >= max}
          className="min-w-40 flex-1 bg-transparent px-1 py-1 text-sm text-slate-100 placeholder:text-slate-500 focus:outline-none"
        />
      </div>
    </div>
  )
}
