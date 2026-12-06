import type { ButtonHTMLAttributes } from 'react'

const VARIANTS = {
  primary: 'bg-sky-600 text-white hover:bg-sky-500 disabled:bg-slate-700 disabled:text-slate-400',
  secondary: 'border border-slate-700 text-slate-200 hover:border-slate-500 disabled:text-slate-500',
  ghost: 'text-slate-300 hover:text-white disabled:text-slate-600',
}

export function Button({ variant = 'primary', className = '', ...props }: ButtonHTMLAttributes<HTMLButtonElement> & {
  variant?: keyof typeof VARIANTS
}) {
  return (
    <button
      type="button"
      {...props}
      className={`rounded-lg px-4 py-2 text-sm font-medium transition-colors focus:outline-none focus-visible:ring-2 focus-visible:ring-sky-400 disabled:cursor-not-allowed ${VARIANTS[variant]} ${className}`}
    />
  )
}
