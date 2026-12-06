import { useCallback, useEffect, useState } from 'react'
import { NavLink, Navigate, Route, Routes, useLocation, useSearchParams } from 'react-router-dom'
import { api } from './api/client'
import type { Me } from './api/types'
import { LoginPage, afterLoginPath } from './pages/LoginPage'
import { AccountPage } from './pages/AccountPage'
import { ApplicationsPage } from './pages/ApplicationsPage'
import { JobDetailPage } from './pages/JobDetailPage'
import { JobsPage } from './pages/JobsPage'
import { PrivacyPage, TermsGate, TermsPage } from './pages/LegalPages'
import { ForgotPasswordPage, ResetPasswordPage } from './pages/PasswordPages'
import { ProfilePage } from './pages/ProfilePage'
import { RadarPage } from './pages/RadarPage'
import { RegisterPage } from './pages/RegisterPage'
import { SettingsPage } from './pages/SettingsPage'

export function App() {
  // undefined = carregando; null = sem sessão
  const [me, setMe] = useState<Me | null | undefined>(undefined)

  /** Recarrega a sessão; quem chama pode esperar (o login só navega depois de confirmar quem entrou). */
  const loadMe = useCallback(
    () =>
      api
        .me()
        .then((m) => {
          setMe(m)
          return m
        })
        .catch(() => {
          setMe(null)
          return null
        }),
    [],
  )

  useEffect(() => {
    void loadMe()
  }, [loadMe])

  return (
    <Routes>
      <Route path="/login" element={<LoginRoute me={me} onLogin={loadMe} />} />
      <Route path="/register" element={<RegisterPage onLogin={loadMe} />} />
      <Route path="/forgot-password" element={<ForgotPasswordPage />} />
      <Route path="/reset-password" element={<ResetPasswordPage />} />
      <Route path="/terms" element={<TermsPage />} />
      <Route path="/privacy" element={<PrivacyPage />} />
      <Route path="*" element={<Protected me={me} reload={loadMe} />} />
    </Routes>
  )
}

/** Já logado (inclusive logo após entrar): vai para onde a pessoa queria ir. */
function LoginRoute({ me, onLogin }: { me: Me | null | undefined; onLogin: () => Promise<Me | null> }) {
  const [params] = useSearchParams()
  if (me) return <Navigate to={afterLoginPath(params.get('next'))} replace />
  return <LoginPage onLogin={onLogin} />
}

function Protected({ me, reload }: { me: Me | null | undefined; reload: () => void }) {
  const location = useLocation()
  if (me === undefined) {
    return <p className="p-6 text-slate-400">Carregando…</p>
  }
  if (me === null) {
    return <Navigate to={`/login?next=${encodeURIComponent(location.pathname)}`} replace />
  }
  if (!me.termsAccepted) {
    return <TermsGate me={me} onAccepted={reload} />
  }
  return (
    <Shell me={me}>
      <Routes>
        <Route path="/radar" element={<RadarPage />} />
        <Route path="/jobs" element={<JobsPage />} />
        <Route path="/jobs/:id" element={<JobDetailPage />} />
        <Route path="/applications" element={<ApplicationsPage />} />
        <Route path="/profile" element={<ProfilePage />} />
        <Route path="/settings" element={<SettingsPage />} />
        <Route path="/account" element={<AccountPage me={me} />} />
        <Route path="*" element={<Navigate to="/radar" replace />} />
      </Routes>
    </Shell>
  )
}

function Shell({ me, children }: { me: Me; children: React.ReactNode }) {
  const link = ({ isActive }: { isActive: boolean }) =>
    `rounded-md px-3 py-1.5 text-sm ${isActive ? 'bg-slate-800 text-white' : 'text-slate-400 hover:text-white'}`

  const logout = async () => {
    await api.logout().catch(() => undefined)
    window.location.hash = '#/login?logout'
    window.location.reload()
  }

  return (
    <div className="min-h-screen">
      <header className="sticky top-0 z-10 border-b border-slate-800 bg-slate-950/90 backdrop-blur">
        <div className="mx-auto flex max-w-6xl items-center justify-between gap-4 px-4 py-3">
          <div className="flex items-center gap-6">
            <span className="font-semibold">
              🎯 Job<span className="text-sky-400">Hunter</span>
            </span>
            <nav className="flex flex-wrap gap-1">
              <NavLink to="/radar" className={link}>
                Radar
              </NavLink>
              <NavLink to="/jobs" end={false} className={link}>
                Vagas
              </NavLink>
              <NavLink to="/applications" className={link}>
                Candidaturas
              </NavLink>
              <NavLink to="/profile" className={link}>
                Perfil
              </NavLink>
              <NavLink to="/settings" className={link}>
                Configurações
              </NavLink>
              <a href="/" title="Painel clássico (métricas de qualidade, administração)" className="rounded-md px-3 py-1.5 text-sm text-slate-500 hover:text-white">
                Painel clássico
              </a>
            </nav>
          </div>
          <div className="flex items-center gap-3 text-sm text-slate-400">
            <NavLink to="/account" title={me.role === 'OWNER' ? 'Administrador — minha conta' : 'Minha conta'} className="hover:text-white">
              {me.displayName ?? me.email}
            </NavLink>
            <button type="button" onClick={logout} className="hover:text-white">
              Sair
            </button>
          </div>
        </div>
      </header>
      <main className="mx-auto max-w-6xl px-4 py-6">{children}</main>
    </div>
  )
}