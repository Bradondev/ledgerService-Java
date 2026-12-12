import { useState, useSyncExternalStore } from 'react'
import { api, downloadFile } from '../lib/api'
import { date, label, money, newIdempotencyKey } from '../lib/format'
import { useLive } from '../lib/live'
import type { Account, Page, Transaction } from '../lib/types'
import { useAsync } from '../lib/useAsync'
import { ErrorBox, Field, Modal } from '../components/Modal'
import { PageTitle } from '../components/PageTitle'

const PAGE_SIZE = 25

// The sidebar's quick-add links to #/transactions?new=1; read it straight from the hash.
function subscribeHash(onChange: () => void) {
  window.addEventListener('hashchange', onChange)
  return () => window.removeEventListener('hashchange', onChange)
}
const wantsNewFromHash = () => new URLSearchParams(window.location.hash.split('?')[1] ?? '').get('new') === '1'

export function TransactionsPage() {
  const { version, notify } = useLive()
  const [accountId, setAccountId] = useState('')
  const [category, setCategory] = useState('')
  const [type, setType] = useState('')
  const [q, setQ] = useState('')
  const [page, setPage] = useState(0)
  const [modal, setModal] = useState<'record' | 'transfer' | Transaction | null>(null)

  const accounts = useAsync(() => api<Account[]>('/api/accounts?includeArchived=true'), [version])
  const categories = useAsync(() => api<string[]>('/api/transactions/categories'), [])
  const params = new URLSearchParams({ page: String(page), size: String(PAGE_SIZE) })
  if (accountId) params.set('accountId', accountId)
  if (category) params.set('category', category)
  if (type) params.set('type', type)
  if (q) params.set('q', q)
  const query = params.toString()
  const txs = useAsync(() => api<Page<Transaction>>(`/api/transactions?${query}`), [query, version])

  const names = new Map((accounts.data ?? []).map((a) => [a.id, a.name]))
  const activeAccounts = (accounts.data ?? []).filter((a) => !a.archived)
  const wantsNew = useSyncExternalStore(subscribeHash, wantsNewFromHash)
  const showRecord = modal === 'record' || (wantsNew && modal === null && activeAccounts.length > 0)
  const closeRecord = () => {
    setModal(null)
    if (wantsNew) window.location.replace('#/transactions')
  }

  // Signed from the point of view of the filtered account, or of "my money" overall.
  function signed(t: Transaction) {
    if (accountId) return t.toAccountId === accountId ? t.amount : -t.amount
    if (t.type === 'TRANSFER') return t.amount
    return t.toAccountId ? t.amount : -t.amount
  }

  async function reverse(t: Transaction) {
    if (!confirm('Reverse this transaction? Its effect on balances will be undone.')) return
    try {
      await api(`/api/transactions/${t.id}`, { method: 'DELETE' })
      txs.reload()
    } catch (e) {
      notify(e instanceof Error ? e.message : 'Could not reverse', 'error')
    }
  }

  const filter = (setter: (v: string) => void) => (e: React.ChangeEvent<HTMLInputElement | HTMLSelectElement>) => {
    setter(e.target.value)
    setPage(0)
  }

  return (
    <>
      <PageTitle title="Track" subtitle="your transactions">
          <button className="btn" onClick={() => downloadFile(`/api/transactions/export${accountId ? `?accountId=${accountId}` : ''}`, 'transactions.csv')}>Export CSV</button>
          <button className="btn" onClick={() => setModal('transfer')} disabled={activeAccounts.length < 2}>Transfer</button>
          <button className="btn primary" onClick={() => setModal('record')} disabled={activeAccounts.length === 0}>Add transaction</button>
      </PageTitle>
      <div className="filters">
        <select value={accountId} onChange={filter(setAccountId)} aria-label="Account">
          <option value="">All accounts</option>
          {(accounts.data ?? []).map((a) => <option key={a.id} value={a.id}>{a.name}</option>)}
        </select>
        <select value={type} onChange={filter(setType)} aria-label="Type">
          <option value="">All types</option>
          {['INCOME', 'EXPENSE', 'TRANSFER', 'ADJUSTMENT'].map((t) => <option key={t} value={t}>{label(t)}</option>)}
        </select>
        <select value={category} onChange={filter(setCategory)} aria-label="Category">
          <option value="">All categories</option>
          {(categories.data ?? []).map((c) => <option key={c} value={c}>{label(c)}</option>)}
        </select>
        <input placeholder="Search description or merchant" value={q} onChange={filter(setQ)} style={{ flex: 1, minWidth: 180 }} />
      </div>
      <ErrorBox error={txs.error} />
      <div className="card table-wrap">
        <table>
          <thead>
            <tr><th>Date</th><th>Description</th><th>Category</th><th>Account</th><th className="num">Amount</th><th /></tr>
          </thead>
          <tbody>
            {(txs.data?.content ?? []).map((t) => {
              const amount = signed(t)
              return (
                <tr key={t.id} className={t.status === 'REVERSED' ? 'reversed' : ''}>
                  <td>{date(t.occurredAt)}</td>
                  <td>
                    {t.merchantName ?? t.description ?? label(t.type)}
                    {t.merchantName && t.description && t.description !== t.merchantName && <div className="small muted">{t.description}</div>}
                  </td>
                  <td>{label(t.category)}</td>
                  <td className="small">
                    {t.type === 'TRANSFER'
                      ? `${names.get(t.fromAccountId ?? '') ?? '?'} → ${names.get(t.toAccountId ?? '') ?? '?'}`
                      : names.get(t.toAccountId ?? t.fromAccountId ?? '') ?? '—'}
                    {t.source === 'PLAID' && <span className="badge" style={{ marginLeft: 6 }}>bank</span>}
                  </td>
                  <td className={`num ${t.type === 'TRANSFER' && !accountId ? '' : amount < 0 ? 'neg' : 'pos'}`}>
                    {t.type === 'TRANSFER' && !accountId ? money(t.amount, t.currency) : `${amount < 0 ? '−' : '+'}${money(Math.abs(amount), t.currency)}`}
                  </td>
                  <td className="num">
                    {t.status === 'POSTED' && (
                      <>
                        <button className="btn link" onClick={() => setModal(t)}>Edit</button>
                        {t.source !== 'PLAID' && <button className="btn link danger" onClick={() => reverse(t)}>Reverse</button>}
                      </>
                    )}
                  </td>
                </tr>
              )
            })}
            {txs.data?.content.length === 0 && <tr><td colSpan={6} className="muted">No transactions match.</td></tr>}
          </tbody>
        </table>
        {txs.data && txs.data.totalPages > 1 && (
          <div className="row" style={{ justifyContent: 'flex-end', marginTop: 10 }}>
            <span className="small muted">Page {page + 1} of {txs.data.totalPages}</span>
            <button className="btn" disabled={page === 0} onClick={() => setPage(page - 1)}>Previous</button>
            <button className="btn" disabled={page + 1 >= txs.data.totalPages} onClick={() => setPage(page + 1)}>Next</button>
          </div>
        )}
      </div>

      {showRecord && <RecordForm accounts={activeAccounts} categories={categories.data ?? []} onClose={closeRecord} onSaved={() => { closeRecord(); txs.reload() }} />}
      {modal === 'transfer' && <TransferForm accounts={activeAccounts} onClose={() => setModal(null)} onSaved={() => { setModal(null); txs.reload() }} />}
      {modal && typeof modal === 'object' && <EditForm tx={modal} categories={categories.data ?? []} onClose={() => setModal(null)} onSaved={() => { setModal(null); txs.reload() }} />}
    </>
  )
}

function useSubmit(onSaved: () => void) {
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  async function run(fn: () => Promise<unknown>) {
    setBusy(true)
    setError(null)
    try {
      await fn()
      onSaved()
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Save failed')
    } finally {
      setBusy(false)
    }
  }
  return { error, busy, run }
}

function RecordForm({ accounts, categories, onClose, onSaved }: { accounts: Account[]; categories: string[]; onClose: () => void; onSaved: () => void }) {
  const [accountId, setAccountId] = useState(accounts[0]?.id ?? '')
  const [type, setType] = useState<'EXPENSE' | 'INCOME'>('EXPENSE')
  const [amount, setAmount] = useState('')
  const [category, setCategory] = useState('FOOD_AND_DRINK')
  const [merchantName, setMerchant] = useState('')
  const [description, setDescription] = useState('')
  const [day, setDay] = useState(new Date().toISOString().slice(0, 10))
  // One key per open form: a double-click can't record the expense twice.
  const [key] = useState(newIdempotencyKey)
  const { error, busy, run } = useSubmit(onSaved)

  return (
    <Modal title="Add transaction" onClose={onClose}>
      <form onSubmit={(e) => {
        e.preventDefault()
        const occurredAt = day === new Date().toISOString().slice(0, 10) ? null : new Date(`${day}T12:00:00Z`).toISOString()
        run(() => api('/api/transactions', {
          method: 'POST', headers: { 'Idempotency-Key': key },
          json: { accountId, type, amount: Number(amount), category: type === 'INCOME' ? 'INCOME' : category, merchantName: merchantName || null, description: description || null, occurredAt },
        }))
      }}>
        <ErrorBox error={error} />
        <div className="row" style={{ marginBottom: 12 }}>
          {(['EXPENSE', 'INCOME'] as const).map((t) => (
            <button type="button" key={t} className={`btn${type === t ? ' primary' : ''}`} onClick={() => setType(t)}>{label(t)}</button>
          ))}
        </div>
        <Field label="Account">
          <select value={accountId} onChange={(e) => setAccountId(e.target.value)}>
            {accounts.map((a) => <option key={a.id} value={a.id}>{a.name}</option>)}
          </select>
        </Field>
        <Field label="Amount"><input type="number" min="0.01" step="0.01" required value={amount} onChange={(e) => setAmount(e.target.value)} /></Field>
        {type === 'EXPENSE' && (
          <Field label="Category">
            <select value={category} onChange={(e) => setCategory(e.target.value)}>
              {categories.filter((c) => c !== 'INCOME' && c !== 'TRANSFER').map((c) => <option key={c} value={c}>{label(c)}</option>)}
            </select>
          </Field>
        )}
        <Field label={type === 'INCOME' ? 'From (payer)' : 'Merchant'}><input value={merchantName} onChange={(e) => setMerchant(e.target.value)} /></Field>
        <Field label="Note"><input value={description} onChange={(e) => setDescription(e.target.value)} /></Field>
        <Field label="Date"><input type="date" max={new Date().toISOString().slice(0, 10)} value={day} onChange={(e) => setDay(e.target.value)} /></Field>
        <div className="modal-actions">
          <button type="button" className="btn" onClick={onClose}>Cancel</button>
          <button className="btn primary" disabled={busy}>Save</button>
        </div>
      </form>
    </Modal>
  )
}

function TransferForm({ accounts, onClose, onSaved }: { accounts: Account[]; onClose: () => void; onSaved: () => void }) {
  const [fromAccountId, setFrom] = useState(accounts[0]?.id ?? '')
  const [toAccountId, setTo] = useState(accounts[1]?.id ?? '')
  const [amount, setAmount] = useState('')
  const [description, setDescription] = useState('')
  const [key] = useState(newIdempotencyKey)
  const { error, busy, run } = useSubmit(onSaved)

  return (
    <Modal title="Transfer between accounts" onClose={onClose}>
      <form onSubmit={(e) => {
        e.preventDefault()
        run(() => api('/api/transactions/transfer', {
          method: 'POST', headers: { 'Idempotency-Key': key },
          json: { fromAccountId, toAccountId, amount: Number(amount), description: description || null },
        }))
      }}>
        <ErrorBox error={error} />
        <Field label="From">
          <select value={fromAccountId} onChange={(e) => setFrom(e.target.value)}>
            {accounts.map((a) => <option key={a.id} value={a.id}>{a.name} ({money(a.balance, a.currency)})</option>)}
          </select>
        </Field>
        <Field label="To">
          <select value={toAccountId} onChange={(e) => setTo(e.target.value)}>
            {accounts.map((a) => <option key={a.id} value={a.id}>{a.name} ({money(a.balance, a.currency)})</option>)}
          </select>
        </Field>
        <Field label="Amount"><input type="number" min="0.01" step="0.01" required value={amount} onChange={(e) => setAmount(e.target.value)} /></Field>
        <Field label="Note"><input value={description} placeholder="e.g. Pay off credit card" onChange={(e) => setDescription(e.target.value)} /></Field>
        <div className="modal-actions">
          <button type="button" className="btn" onClick={onClose}>Cancel</button>
          <button className="btn primary" disabled={busy}>Transfer</button>
        </div>
      </form>
    </Modal>
  )
}

function EditForm({ tx, categories, onClose, onSaved }: { tx: Transaction; categories: string[]; onClose: () => void; onSaved: () => void }) {
  const [description, setDescription] = useState(tx.description ?? '')
  const [merchantName, setMerchant] = useState(tx.merchantName ?? '')
  const [category, setCategory] = useState(tx.category ?? 'OTHER')
  const { error, busy, run } = useSubmit(onSaved)

  return (
    <Modal title="Edit transaction" onClose={onClose}>
      <form onSubmit={(e) => {
        e.preventDefault()
        run(() => api(`/api/transactions/${tx.id}`, { method: 'PATCH', json: { description, merchantName, category } }))
      }}>
        <ErrorBox error={error} />
        <p className="small muted">{money(tx.amount, tx.currency)} on {date(tx.occurredAt)}. To change the amount, reverse it and add a new one.</p>
        <Field label="Category">
          <select value={category} onChange={(e) => setCategory(e.target.value)}>
            {categories.map((c) => <option key={c} value={c}>{label(c)}</option>)}
          </select>
        </Field>
        <Field label="Merchant"><input value={merchantName} onChange={(e) => setMerchant(e.target.value)} /></Field>
        <Field label="Description"><input value={description} onChange={(e) => setDescription(e.target.value)} /></Field>
        <div className="modal-actions">
          <button type="button" className="btn" onClick={onClose}>Cancel</button>
          <button className="btn primary" disabled={busy}>Save</button>
        </div>
      </form>
    </Modal>
  )
}
