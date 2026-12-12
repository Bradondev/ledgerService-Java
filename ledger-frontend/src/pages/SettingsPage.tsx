import { useState } from 'react'
import { api } from '../lib/api'
import { useAuth } from '../lib/auth'
import { useLive } from '../lib/live'
import { ErrorBox, Field } from '../components/Modal'
import { PageTitle } from '../components/PageTitle'
import { SuccessCheck, SwapText } from '../components/Motion'

const CURRENCIES = ['USD', 'EUR', 'GBP', 'CAD', 'AUD', 'JPY', 'CHF', 'MXN', 'INR']

export function SettingsPage() {
  const { user, refreshUser, logout } = useAuth()
  const { notify } = useLive()
  const [displayName, setDisplayName] = useState(user?.displayName ?? '')
  const [baseCurrency, setBaseCurrency] = useState(user?.baseCurrency ?? 'USD')
  const [currentPassword, setCurrent] = useState('')
  const [newPassword, setNew] = useState('')
  const [error, setError] = useState<string | null>(null)
  // Which form just saved, so its button can read "Saved" for a moment.
  const [saved, setSaved] = useState<'profile' | 'password' | null>(null)

  async function attempt(fn: () => Promise<unknown>, success: string, form?: 'profile' | 'password') {
    setError(null)
    try {
      await fn()
      notify(success, 'success')
      if (form) {
        setSaved(form)
        setTimeout(() => setSaved((s) => (s === form ? null : s)), 2000)
      }
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Request failed')
    }
  }

  return (
    <>
      <PageTitle title="Adjust" subtitle="your settings" />
      <ErrorBox error={error} />
      <div className="grid cols-2">
        <form className="card" onSubmit={(e) => {
          e.preventDefault()
          attempt(async () => {
            await api('/api/users/me', { method: 'PATCH', json: { displayName, baseCurrency } })
            await refreshUser()
          }, 'Profile saved', 'profile')
        }}>
          <h2>Profile</h2>
          <Field label="Email"><input value={user?.email ?? ''} disabled /></Field>
          <Field label="Name"><input value={displayName} onChange={(e) => setDisplayName(e.target.value)} /></Field>
          <Field label="Show totals in">
            <select value={baseCurrency} onChange={(e) => setBaseCurrency(e.target.value)}>
              {CURRENCIES.map((c) => <option key={c}>{c}</option>)}
            </select>
          </Field>
          <button className="btn primary swap-btn">
            {saved === 'profile' && <SuccessCheck size={16} />}
            <SwapText>{saved === 'profile' ? 'Saved' : 'Save'}</SwapText>
          </button>
        </form>
        <form className="card" onSubmit={(e) => {
          e.preventDefault()
          attempt(async () => {
            await api('/api/users/me/password', { method: 'PUT', json: { currentPassword, newPassword } })
            setCurrent('')
            setNew('')
          }, 'Password changed', 'password')
        }}>
          <h2>Password</h2>
          <Field label="Current password"><input type="password" required autoComplete="current-password" value={currentPassword} onChange={(e) => setCurrent(e.target.value)} /></Field>
          <Field label="New password"><input type="password" required minLength={8} autoComplete="new-password" value={newPassword} onChange={(e) => setNew(e.target.value)} /></Field>
          <button className="btn swap-btn">
            {saved === 'password' && <SuccessCheck size={16} />}
            <SwapText>{saved === 'password' ? 'Password changed' : 'Change password'}</SwapText>
          </button>
        </form>
      </div>
      <div className="card" style={{ marginTop: 16 }}>
        <h2>Delete account</h2>
        <p className="muted small">Permanently deletes your login. This can't be undone.</p>
        <button className="btn danger" onClick={() => {
          if (confirm('Delete your account permanently?')) attempt(async () => { await api('/api/users/me', { method: 'DELETE' }); logout() }, 'Account deleted')
        }}>Delete my account</button>
      </div>
    </>
  )
}
