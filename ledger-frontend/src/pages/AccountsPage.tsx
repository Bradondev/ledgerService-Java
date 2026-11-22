import { useState } from 'react'
import { api } from '../lib/api'
import { label, money } from '../lib/format'
import { useLive } from '../lib/live'
import { LIABILITY_SUBTYPES, SUBTYPES, type Account, type AccountSubtype } from '../lib/types'
import { useAsync } from '../lib/useAsync'
import { ErrorBox, Field, Modal } from '../components/Modal'

export function AccountsPage() {
  const { version, notify } = useLive()
  const [showArchived, setShowArchived] = useState(false)
  const [editing, setEditing] = useState<Account | 'new' | null>(null)
  const accounts = useAsync(() => api<Account[]>(`/api/accounts?includeArchived=${showArchived}`), [showArchived, version])

  async function remove(a: Account) {
    if (!confirm(`Delete "${a.name}"? Accounts with history are archived instead.`)) return
    try {
      const r = await api<{ outcome: string }>(`/api/accounts/${a.id}`, { method: 'DELETE' })
      notify(r.outcome === 'DELETED' ? 'Account deleted' : 'Account archived (it has history)')
      accounts.reload()
    } catch (e) {
      notify(e instanceof Error ? e.message : 'Delete failed')
    }
  }

  return (
    <>
      <div className="page-head">
        <h1>Accounts</h1>
        <div className="row">
          <label className="row small"><input type="checkbox" checked={showArchived} onChange={(e) => setShowArchived(e.target.checked)} /> Show archived</label>
          <button className="btn primary" onClick={() => setEditing('new')}>Add account</button>
        </div>
      </div>
      <ErrorBox error={accounts.error} />
      <div className="card table-wrap">
        <table>
          <thead>
            <tr><th>Name</th><th>Type</th><th>Institution</th><th>Source</th><th className="num">Balance</th><th /></tr>
          </thead>
          <tbody>
            {(accounts.data ?? []).map((a) => (
              <tr key={a.id}>
                <td>{a.name}{a.mask && <span className="muted"> ··{a.mask}</span>} {a.archived && <span className="badge">archived</span>}</td>
                <td>{label(a.subtype)}</td>
                <td>{a.institution ?? '—'}</td>
                <td><span className="badge">{a.source === 'PLAID' ? 'Linked' : 'Manual'}</span></td>
                <td className={`num ${a.balance < 0 ? 'neg' : ''}`}>{money(a.balance, a.currency)}</td>
                <td className="num">
                  <button className="btn link" onClick={() => setEditing(a)}>Edit</button>
                  <button className="btn link danger" onClick={() => remove(a)}>Delete</button>
                </td>
              </tr>
            ))}
            {accounts.data?.length === 0 && <tr><td colSpan={6} className="muted">No accounts yet.</td></tr>}
          </tbody>
        </table>
      </div>
      {editing && (
        <AccountForm account={editing === 'new' ? null : editing}
          onClose={() => setEditing(null)}
          onSaved={() => { setEditing(null); accounts.reload() }} />
      )}
    </>
  )
}

function AccountForm({ account, onClose, onSaved }: { account: Account | null; onClose: () => void; onSaved: () => void }) {
  const [name, setName] = useState(account?.name ?? '')
  const [subtype, setSubtype] = useState<AccountSubtype>(account?.subtype ?? 'CHECKING')
  const [institution, setInstitution] = useState(account?.institution ?? '')
  const [currency, setCurrency] = useState(account?.currency ?? 'USD')
  const [opening, setOpening] = useState('')
  const [archived, setArchived] = useState(account?.archived ?? false)
  const [error, setError] = useState<string | null>(null)
  const isLiability = LIABILITY_SUBTYPES.includes(subtype)
  // Once created, an account can't switch between asset and liability.
  const allowed = account ? SUBTYPES.filter((s) => LIABILITY_SUBTYPES.includes(s) === (account.accountType === 'LIABILITY')) : SUBTYPES

  async function submit(e: React.FormEvent) {
    e.preventDefault()
    try {
      if (account) {
        await api(`/api/accounts/${account.id}`, { method: 'PATCH', json: { name, subtype, institution, archived } })
      } else {
        await api('/api/accounts', {
          method: 'POST',
          json: { name, subtype, institution, currency: currency.toUpperCase(), openingBalance: opening ? Number(opening) : null },
        })
      }
      onSaved()
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Save failed')
    }
  }

  return (
    <Modal title={account ? 'Edit account' : 'Add account'} onClose={onClose}>
      <form onSubmit={submit}>
        <ErrorBox error={error} />
        <Field label="Name"><input required value={name} onChange={(e) => setName(e.target.value)} /></Field>
        <Field label="Type">
          <select value={subtype} onChange={(e) => setSubtype(e.target.value as AccountSubtype)}>
            {allowed.map((s) => <option key={s} value={s}>{label(s)}</option>)}
          </select>
        </Field>
        <Field label="Institution"><input value={institution} placeholder="e.g. Chase" onChange={(e) => setInstitution(e.target.value)} /></Field>
        {!account && (
          <>
            <Field label="Currency"><input value={currency} maxLength={3} onChange={(e) => setCurrency(e.target.value)} /></Field>
            <Field label={isLiability ? 'Amount owed today' : 'Current balance'}>
              <input type="number" step="0.01" value={opening} onChange={(e) => setOpening(e.target.value)} />
            </Field>
          </>
        )}
        {account && (
          <label className="row small" style={{ marginBottom: 12 }}>
            <input type="checkbox" checked={archived} onChange={(e) => setArchived(e.target.checked)} /> Archived
          </label>
        )}
        <div className="modal-actions">
          <button type="button" className="btn" onClick={onClose}>Cancel</button>
          <button className="btn primary">Save</button>
        </div>
      </form>
    </Modal>
  )
}
