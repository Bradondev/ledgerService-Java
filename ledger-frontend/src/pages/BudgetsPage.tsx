import { useState } from 'react'
import { api } from '../lib/api'
import { useAuth } from '../lib/auth'
import { label, money } from '../lib/format'
import { useLive } from '../lib/live'
import type { BudgetProgress } from '../lib/types'
import { useAsync } from '../lib/useAsync'
import { ErrorBox, Field, Modal } from '../components/Modal'
import { PageTitle } from '../components/PageTitle'

const STATUS = {
  OK: { color: 'var(--good)', text: 'On track' },
  WARNING: { color: 'var(--warning)', text: 'Close to limit' },
  OVER: { color: 'var(--critical)', text: 'Over budget' },
}

// Status is always spelled out next to the colored meter, never color alone.
export function BudgetMeter({ budget }: { budget: BudgetProgress }) {
  const s = STATUS[budget.status]
  return (
    <div>
      <div className="row" style={{ justifyContent: 'space-between' }}>
        <strong>{label(budget.category)}</strong>
        <span className="small" style={{ color: budget.status === 'OVER' ? 'var(--critical-text)' : 'var(--text-secondary)' }}>
          {budget.status === 'OVER' ? '▲ ' : ''}{s.text}
        </span>
      </div>
      <div className="meter" role="meter" aria-valuenow={budget.percentUsed} aria-valuemin={0} aria-valuemax={100} aria-label={`${label(budget.category)} budget used`}>
        <div style={{ width: `${Math.min(100, budget.percentUsed)}%`, background: s.color }} />
      </div>
      <div className="small muted">{money(budget.spent, budget.currency)} of {money(budget.monthlyLimit, budget.currency)} · {budget.percentUsed}%</div>
    </div>
  )
}

export function BudgetsPage() {
  const { version, notify } = useLive()
  const [editing, setEditing] = useState<BudgetProgress | 'new' | null>(null)
  const budgets = useAsync(() => api<BudgetProgress[]>('/api/budgets'), [version])
  const categories = useAsync(() => api<string[]>('/api/transactions/categories'), [])

  async function remove(b: BudgetProgress) {
    if (!confirm(`Delete the ${label(b.category)} budget?`)) return
    try {
      await api(`/api/budgets/${b.id}`, { method: 'DELETE' })
      budgets.reload()
    } catch (e) {
      notify(e instanceof Error ? e.message : 'Delete failed', 'error')
    }
  }

  const used = new Set((budgets.data ?? []).map((b) => b.category))
  const available = (categories.data ?? []).filter((c) => !used.has(c) && c !== 'INCOME' && c !== 'TRANSFER')

  return (
    <>
      <PageTitle title="Plan" subtitle="your budgets">
        <button className="btn primary" onClick={() => setEditing('new')} disabled={available.length === 0}>Add budget</button>
      </PageTitle>
      <p className="muted small" style={{ marginTop: -10 }}>Monthly limits per category. You get a live alert the first time a budget goes over each month.</p>
      <ErrorBox error={budgets.error} />
      <div className="grid fill-grid">
        {(budgets.data ?? []).map((b) => (
          <div className="card" key={b.id}>
            <BudgetMeter budget={b} />
            <div className="row" style={{ justifyContent: 'flex-end', marginTop: 6 }}>
              <button className="btn link" onClick={() => setEditing(b)}>Edit</button>
              <button className="btn link danger" onClick={() => remove(b)}>Delete</button>
            </div>
          </div>
        ))}
      </div>
      {budgets.data?.length === 0 && <p className="muted">No budgets yet.</p>}
      {editing && (
        <BudgetForm budget={editing === 'new' ? null : editing} categories={available}
          onClose={() => setEditing(null)} onSaved={() => { setEditing(null); budgets.reload() }} />
      )}
    </>
  )
}

function BudgetForm({ budget, categories, onClose, onSaved }: { budget: BudgetProgress | null; categories: string[]; onClose: () => void; onSaved: () => void }) {
  const { user } = useAuth()
  const [category, setCategory] = useState(budget?.category ?? categories[0] ?? '')
  const [limit, setLimit] = useState(budget ? String(budget.monthlyLimit) : '')
  const [error, setError] = useState<string | null>(null)
  const currency = budget?.currency ?? user?.baseCurrency ?? 'USD'

  async function submit(e: React.FormEvent) {
    e.preventDefault()
    try {
      const json = { category, monthlyLimit: Number(limit), currency }
      if (budget) await api(`/api/budgets/${budget.id}`, { method: 'PUT', json })
      else await api('/api/budgets', { method: 'POST', json })
      onSaved()
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Save failed')
    }
  }

  return (
    <Modal title={budget ? `Edit ${label(budget.category)} budget` : 'Add budget'} onClose={onClose}>
      <form onSubmit={submit}>
        <ErrorBox error={error} />
        {!budget && (
          <Field label="Category">
            <select value={category} onChange={(e) => setCategory(e.target.value)}>
              {categories.map((c) => <option key={c} value={c}>{label(c)}</option>)}
            </select>
          </Field>
        )}
        <Field label={`Monthly limit (${currency})`}>
          <input type="number" min="0.01" step="0.01" required value={limit} onChange={(e) => setLimit(e.target.value)} />
        </Field>
        <div className="modal-actions">
          <button type="button" className="btn" onClick={onClose}>Cancel</button>
          <button className="btn primary">Save</button>
        </div>
      </form>
    </Modal>
  )
}
