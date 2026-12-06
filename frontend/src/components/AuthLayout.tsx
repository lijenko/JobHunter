import type { ReactNode } from 'react'

/** Layout das telas públicas (login, cadastro, senha): cartão centralizado. */
export function AuthLayout({ title, subtitle, children, footer }: {
  title: string
  subtitle?: string
  children: ReactNode
  footer?: ReactNode
}) {
  return (
    <div className="flex min-h-screen items-center justify-center px-4 py-10">
      <div className="w-full max-w-md">
        <p className="mb-6 text-center text-xl font-semibold">
          🎯 Job<span className="text-sky-400">Hunter</span>
        </p>
        <div className="rounded-xl border border-slate-800 bg-slate-900/60 p-6 shadow-sm">
          <h1 className="text-lg font-semibold">{title}</h1>
          {subtitle && <p className="mt-1 text-sm text-slate-400">{subtitle}</p>}
          <div className="mt-5">{children}</div>
        </div>
        {footer && <div className="mt-4 text-center text-sm text-slate-400">{footer}</div>}
      </div>
    </div>
  )
}

/** Campo de formulário com rótulo. */
export function Field({ label, type = 'text', value, onChange, autoComplete, required = true, hint }: {
  label: string
  type?: string
  value: string
  onChange: (value: string) => void
  autoComplete?: string
  required?: boolean
  hint?: string
}) {
  return (
    <label className="mb-4 block">
      <span className="mb-1 block text-sm font-medium text-slate-200">{label}</span>
      <input
        type={type}
        value={value}
        required={required}
        autoComplete={autoComplete}
        onChange={(e) => onChange(e.target.value)}
        className="w-full rounded-lg border border-slate-800 bg-slate-950/40 px-3 py-2 text-sm text-slate-100 focus:border-sky-500 focus:outline-none"
      />
      {hint && <span className="mt-1 block text-xs text-slate-400">{hint}</span>}
    </label>
  )
}

export function Alert({ kind, children }: { kind: 'error' | 'success' | 'info'; children: ReactNode }) {
  const styles = {
    error: 'border-red-900 bg-red-950/40 text-red-200',
    success: 'border-emerald-900 bg-emerald-950/40 text-emerald-200',
    info: 'border-sky-900 bg-sky-950/40 text-sky-200',
  }
  return <p role={kind === 'error' ? 'alert' : 'status'} className={`mb-4 rounded-lg border p-3 text-sm ${styles[kind]}`}>{children}</p>
}
