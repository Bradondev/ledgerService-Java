import { useCallback, useEffect, useMemo, useState } from 'react'
import { api, getToken, setToken, setUnauthorizedHandler } from './lib/api'
import { AuthContext, type AuthState } from './lib/auth'
import { useLedgerEvents, type LedgerEvent } from './lib/events'
import { label, money } from './lib/format'
import { LiveContext } from './lib/live'
import type { AuthResponse, User } from './lib/types'
import { AuthPage } from './pages/AuthPage'
import { Dashboard } from './pages/Dashboard'
import { AccountsPage } from './pages/AccountsPage'
import { TransactionsPage } from './pages/TransactionsPage'
import { BudgetsPage } from './pages/BudgetsPage'
import { BanksPage } from './pages/BanksPage'
import { AdminPage } from './pages/AdminPage'
import { SettingsPage } from './pages/SettingsPage'

const ROUTES = [
  { path: 'dashboard', title: 'Dashboard' },
  { path: 'accounts', title: 'Accounts' },
  { path: 'transactions', title: 'Transactions' },
  { path: 'budgets', title: 'Budgets' },
  { path: 'banks', title: 'Linked banks' },
  { path: 'settings', title: 'Settings' },
  { path: 'admin', title: 'Admin', adminOnly: true },
]

function currentRoute() {
  return window.location.hash.replace(/^#\/?/, '').split('?')[0] || 'dashboard'
}

// Human-readable toast text for each live event type.
function describe(event: LedgerEvent): string | null {
  const d = event.data
  switch (event.type) {
    case 'transaction.created':
      return `${label(String(d.type))} recorded: ${money(Number(d.amount), String(d.currency))}`
    case 'transaction.reversed':
      return 'Transaction reversed'
    case 'sync.completed':
      return `${d.institution || 'Bank'} synced: ${d.added} new, ${d.modified} updated`
    case 'budget.exceeded':
      return `Over budget: ${label(String(d.category))} (${money(Number(d.spent), String(d.currency))} of ${money(Number(d.monthlyLimit), String(d.currency))})`
    case 'connection.removed':
      return 'Bank disconnected'
    default:
      return null
  }
}

export default function App() {
  const [user, setUser] = useState<User | null>(null)
  const [booting, setBooting] = useState(() => getToken() !== null)
  const [route, setRoute] = useState(currentRoute)
  const [version, setVersion] = useState(0)
  const [connected, setConnected] = useState(false)
  const [toasts, setToasts] = useState<{ id: number; text: string }[]>([])

  const logout = useCallback(() => {
    setToken(null)
    setUser(null)
  }, [])

  const notify = useCallback((text: string) => {
    const id = Date.now() + Math.random()
    setToasts((t) => [...t.slice(-3), { id, text }])
    setTimeout(() => setToasts((t) => t.filter((x) => x.id !== id)), 5000)
  }, [])

  useEffect(() => {
    setUnauthorizedHandler(logout)
    const onHash = () => setRoute(currentRoute())
    window.addEventListener('hashchange', onHash)
    return () => window.removeEventListener('hashchange', onHash)
  }, [logout])

  // Restore a saved session.
  useEffect(() => {
    if (!getToken()) return
    api<User>('/api/users/me')
      .then(setUser, () => setToken(null))
      .finally(() => setBooting(false))
  }, [])

  const auth = useMemo<AuthState>(() => {
    const accept = (r: AuthResponse) => {
      setToken(r.token)
      setUser(r.user)
    }
    return {
      user,
      logout,
      login: async (email, password) => accept(await api<AuthResponse>('/api/auth/login', { method: 'POST', json: { email, password } })),
      register: async (email, password, displayName) =>
        accept(await api<AuthResponse>('/api/auth/register', { method: 'POST', json: { email, password, displayName } })),
      refreshUser: async () => setUser(await api<User>('/api/users/me')),
    }
  }, [user, logout])

  useLedgerEvents(user !== null, (event) => {
    if (event.type === 'connected') {
      setConnected(true)
      return
    }
    setVersion((v) => v + 1)
    const text = describe(event)
    if (text) notify(text)
  })

  const live = useMemo(() => ({ version, connected: connected && user !== null, notify }), [version, connected, user, notify])

  if (booting) return null
  if (!user) {
    return (
      <AuthContext.Provider value={auth}>
        <AuthPage />
      </AuthContext.Provider>
    )
  }

  const isAdmin = user.role === 'ADMIN'
  const routes = ROUTES.filter((r) => !r.adminOnly || isAdmin)
  const active = routes.some((r) => r.path === route) ? route : 'dashboard'

  return (
    <AuthContext.Provider value={auth}>
      <LiveContext.Provider value={live}>
        <div className="app">
          <nav className="sidebar" aria-label="Main">
            <div className="brand">Ledger</div>
            {routes.map((r) => (
              <a key={r.path} href={`#/${r.path}`} className={`nav-link${active === r.path ? ' active' : ''}`}>
                {r.title}
              </a>
            ))}
            <div className="sidebar-footer">
              <span>
                {user.displayName} {isAdmin && <span className="badge admin">admin</span>}
              </span>
              <span className={`live${live.connected ? ' on' : ''}`}>{live.connected ? 'Live' : 'Offline'}</span>
              <button className="btn link" style={{ padding: 0, textAlign: 'left' }} onClick={logout}>Log out</button>
            </div>
          </nav>
          <main className="main">
            {active === 'dashboard' && <Dashboard />}
            {active === 'accounts' && <AccountsPage />}
            {active === 'transactions' && <TransactionsPage />}
            {active === 'budgets' && <BudgetsPage />}
            {active === 'banks' && <BanksPage />}
            {active === 'settings' && <SettingsPage />}
            {active === 'admin' && isAdmin && <AdminPage />}
          </main>
        </div>
        <div className="toasts" aria-live="polite">
          {toasts.map((t) => <div key={t.id} className="toast">{t.text}</div>)}
        </div>
      </LiveContext.Provider>
    </AuthContext.Provider>
  )
}
