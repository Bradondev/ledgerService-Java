import { useState } from 'react'
import { useAuth } from '../lib/auth'
import { ErrorBox, Field } from '../components/Modal'

export function AuthPage() {
  const { login, register } = useAuth()
  const [mode, setMode] = useState<'login' | 'register'>('login')
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [displayName, setDisplayName] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  async function submit(e: React.FormEvent) {
    e.preventDefault()
    setBusy(true)
    setError(null)
    try {
      if (mode === 'login') await login(email, password)
      else await register(email, password, displayName)
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Something went wrong')
    } finally {
      setBusy(false)
    }
  }

  return (
    <div className="auth-wrap">
      <form className="card auth-card" onSubmit={submit}>
        <h1 style={{ marginBottom: 4 }}>Ledger</h1>
        <p className="muted" style={{ marginTop: 0 }}>All your accounts, one balance sheet.</p>
        <ErrorBox error={error} />
        <Field label="Email">
          <input type="email" autoComplete="email" required value={email} onChange={(e) => setEmail(e.target.value)} />
        </Field>
        {mode === 'register' && (
          <Field label="Name">
            <input value={displayName} onChange={(e) => setDisplayName(e.target.value)} />
          </Field>
        )}
        <Field label="Password">
          <input type="password" required minLength={mode === 'register' ? 8 : undefined}
            autoComplete={mode === 'login' ? 'current-password' : 'new-password'}
            value={password} onChange={(e) => setPassword(e.target.value)} />
        </Field>
        <button className="btn primary" style={{ width: '100%' }} disabled={busy}>
          {mode === 'login' ? 'Log in' : 'Create account'}
        </button>
        <p className="small muted" style={{ textAlign: 'center', marginBottom: 0 }}>
          {mode === 'login' ? 'New here? ' : 'Already registered? '}
          <button type="button" className="btn link" onClick={() => setMode(mode === 'login' ? 'register' : 'login')}>
            {mode === 'login' ? 'Create an account' : 'Log in'}
          </button>
        </p>
      </form>
    </div>
  )
}
