import { useEffect, useState } from 'react'
import { NavLink, Navigate, Route, Routes } from 'react-router-dom'
import { api } from './api/client'
import type { Me } from './api/types'
import { SettingsPage } from './pages/SettingsPage'

export function App() {
  const [me, setMe] = useState<Me | null>(null)

  useEffect(() => {
    api.me().then(setMe).catch(() => setMe(null))
  }, [])

  const link = ({ isActive }: { isActive: boolean }) =>
    `rounded-md px-3 py-1.5 text-sm ${isActive ? 'bg-slate-800 text-white' : 'text-slate-400 hover:text-white'}`

  return (
    <div className="min-h-screen">
      <header className="sticky top-0 z-10 border-b border-slate-800 bg-slate-950/90 backdrop-blur">
        <div className="mx-auto flex max-w-6xl items-center justify-between gap-4 px-4 py-3">
          <div className="flex items-center gap-6">
            <span className="font-semibold">
              🎯 Job<span className="text-sky-400">Hunter</span>
            </span>
            <nav className="flex gap-1">
              <a href="/" className="rounded-md px-3 py-1.5 text-sm text-slate-400 hover:text-white">
                Vagas
              </a>
              <NavLink to="/settings" className={link}>
                Configurações
              </NavLink>
            </nav>
          </div>
          <div className="flex items-center gap-3 text-sm text-slate-400">
            {me && <span title={me.role === 'OWNER' ? 'Administrador' : 'Usuário'}>{me.displayName ?? me.email}</span>}
            <a href="/logout" className="hover:text-white">
              Sair
            </a>
          </div>
        </div>
      </header>
      <main className="mx-auto max-w-6xl px-4 py-6">
        <Routes>
          <Route path="/settings" element={<SettingsPage />} />
          <Route path="*" element={<Navigate to="/settings" replace />} />
        </Routes>
      </main>
    </div>
  )
}
