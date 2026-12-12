import { useState } from 'react'
import { api } from '../lib/api'
import { dateTime } from '../lib/format'
import { useLive } from '../lib/live'
import type { Connection, SyncResult } from '../lib/types'
import { useAsync } from '../lib/useAsync'
import { ErrorBox } from '../components/Modal'
import { PageTitle } from '../components/PageTitle'

interface PlaidHandler { open: () => void }
declare global {
  interface Window {
    Plaid?: { create: (config: { token: string; onSuccess: (publicToken: string) => void; onExit: () => void }) => PlaidHandler }
  }
}

const PLAID_SCRIPT = 'https://cdn.plaid.com/link/v2/stable/link-initialize.js'

function loadPlaid(): Promise<void> {
  if (window.Plaid) return Promise.resolve()
  return new Promise((resolve, reject) => {
    const s = document.createElement('script')
    s.src = PLAID_SCRIPT
    s.onload = () => resolve()
    s.onerror = () => reject(new Error('Could not load Plaid Link'))
    document.head.appendChild(s)
  })
}

export function BanksPage() {
  const { version, notify } = useLive()
  const status = useAsync(() => api<{ configured: boolean }>('/api/plaid/status'), [])
  const connections = useAsync(() => api<Connection[]>('/api/connections'), [version])
  const [busy, setBusy] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)

  async function guarded(key: string, fn: () => Promise<void>) {
    setBusy(key)
    setError(null)
    try {
      await fn()
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Request failed')
    } finally {
      setBusy(null)
    }
  }

  const reportSync = (r: SyncResult) =>
    notify(`${r.institutionName ?? 'Bank'}: ${r.accountsSynced} accounts, ${r.transactionsAdded} new transactions`, 'success')

  // Real Plaid Link flow: link token -> Plaid's bank-login popup -> exchange.
  const connectWithLink = () => guarded('link', async () => {
    await loadPlaid()
    const { linkToken } = await api<{ linkToken: string }>('/api/plaid/link-token', { method: 'POST' })
    await new Promise<void>((resolve) => {
      window.Plaid!.create({
        token: linkToken,
        onSuccess: (publicToken) => {
          api<SyncResult>('/api/plaid/exchange', { method: 'POST', json: { publicToken } })
            .then(reportSync, (e) => setError(e.message))
            .finally(() => { connections.reload(); resolve() })
        },
        onExit: () => resolve(),
      }).open()
    })
  })

  const connectSandbox = () => guarded('sandbox', async () => {
    reportSync(await api<SyncResult>('/api/plaid/sandbox/connect', { method: 'POST', json: {} }))
    connections.reload()
  })

  const sync = (c: Connection) => guarded(c.id, async () => {
    reportSync(await api<SyncResult>(`/api/connections/${c.id}/sync`, { method: 'POST' }))
    connections.reload()
  })

  const remove = (c: Connection) => {
    if (!confirm(`Disconnect ${c.institutionName}? Imported history is kept as archived accounts.`)) return
    guarded(c.id, async () => {
      await api(`/api/connections/${c.id}`, { method: 'DELETE' })
      connections.reload()
    })
  }

  return (
    <>
      <PageTitle title="Connect" subtitle="your banks">
          <button className="btn" onClick={connectSandbox} disabled={!status.data?.configured || busy !== null}>
            {busy === 'sandbox' ? 'Connecting…' : 'Add test bank (sandbox)'}
          </button>
          <button className="btn primary" onClick={connectWithLink} disabled={!status.data?.configured || busy !== null}>
            {busy === 'link' ? 'Opening…' : 'Connect a bank'}
          </button>
      </PageTitle>
      {status.data && !status.data.configured && (
        <div className="error">Bank linking is off: the server has no Plaid credentials (PLAID_CLIENT_ID / PLAID_SECRET).</div>
      )}
      <ErrorBox error={error ?? connections.error} />
      <p className="muted small" style={{ marginTop: -6 }}>
        Banks are linked through Plaid. Accounts and transactions sync automatically every few hours, and balances are reconciled with what your bank reports.
      </p>
      <div className="card table-wrap">
        <table>
          <thead><tr><th>Institution</th><th>Accounts</th><th>Status</th><th>Last synced</th><th /></tr></thead>
          <tbody>
            {(connections.data ?? []).map((c) => (
              <tr key={c.id}>
                <td>{c.institutionName}</td>
                <td>{c.accountCount}</td>
                <td>
                  {c.status === 'ACTIVE' ? <span className="pos">● Connected</span> : <span className="neg" title={c.lastError ?? ''}>▲ Needs attention</span>}
                  {c.lastError && <div className="small muted">{c.lastError}</div>}
                </td>
                <td>{dateTime(c.lastSyncedAt)}</td>
                <td className="num">
                  <button className="btn link" disabled={busy !== null} onClick={() => sync(c)}>{busy === c.id ? 'Syncing…' : 'Sync now'}</button>
                  <button className="btn link danger" disabled={busy !== null} onClick={() => remove(c)}>Disconnect</button>
                </td>
              </tr>
            ))}
            {connections.data?.length === 0 && <tr><td colSpan={5} className="muted">No banks linked yet.</td></tr>}
          </tbody>
        </table>
      </div>
    </>
  )
}
