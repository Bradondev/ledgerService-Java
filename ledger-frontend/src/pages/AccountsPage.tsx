import { useLayoutEffect, useRef, useState, useSyncExternalStore } from 'react'
import { api } from '../lib/api'
import { date, label, money, monthLabel } from '../lib/format'
import { useLive } from '../lib/live'
import { LIABILITY_SUBTYPES, SUBTYPES, type Account, type AccountSubtype, type Page, type Transaction } from '../lib/types'
import { useAsync } from '../lib/useAsync'
import { ErrorBox, Field, Modal } from '../components/Modal'
import { PageTitle } from '../components/PageTitle'
import { AccountCard } from '../components/AccountCard'
import { isLiability } from '../lib/accounts'
import { LineChart } from '../components/Charts'
import { Icon } from '../components/Icons'
import { Tilt } from '../components/Motion'

// Scroll distance that moves the wallet forward by one card.
const STEP = 110

// #/accounts/<id> opens the detail view; reading it from the hash keeps the browser back button working.
function subscribeHash(onChange: () => void) {
  window.addEventListener('hashchange', onChange)
  return () => window.removeEventListener('hashchange', onChange)
}
const accountIdFromHash = () => window.location.hash.replace(/^#\/?/, '').split('?')[0].split('/')[1] ?? null

export function AccountsPage() {
  const { version, notify } = useLive()
  const [showArchived, setShowArchived] = useState(false)
  const [editing, setEditing] = useState<Account | 'new' | null>(null)
  // Always load archived accounts too, so each card's colour (its list position) never shifts.
  const accounts = useAsync(() => api<Account[]>('/api/accounts?includeArchived=true'), [version])
  const all = accounts.data ?? []
  const visible = all.filter((a) => showArchived || !a.archived)

  const openId = useSyncExternalStore(subscribeHash, accountIdFromHash)
  // Keep the last opened account rendered while the view slides back to the list.
  const [shownId, setShownId] = useState(openId)
  if (openId && openId !== shownId) setShownId(openId)
  const shown = all.find((a) => a.id === shownId) ?? null

  async function remove(a: Account) {
    if (!confirm(`Delete "${a.name}"? Accounts with history are archived instead.`)) return
    try {
      const r = await api<{ outcome: string }>(`/api/accounts/${a.id}`, { method: 'DELETE' })
      notify(r.outcome === 'DELETED' ? 'Account deleted' : 'Account archived (it has history)', 'success')
      window.location.hash = '#/accounts'
      accounts.reload()
    } catch (e) {
      notify(e instanceof Error ? e.message : 'Delete failed', 'error')
    }
  }

  // Liability balances are already negative, so a plain sum is the net position (same-currency accounts only).
  const total = visible.reduce((sum, a) => sum + (a.currency === visible[0]?.currency ? a.balance : 0), 0)

  return (
    <div className="acct-viewport">
      <div className={`acct-track${openId ? ' detail' : ''}`}>
        <section className="acct-pane" inert={openId !== null} aria-label="Accounts">
          <PageTitle className="wallet-head" title="Manage" subtitle="your accounts">
            <button className="btn" aria-pressed={showArchived} onClick={() => setShowArchived((v) => !v)}>
              {showArchived ? 'Hide archived' : 'Show archived'}
            </button>
          </PageTitle>
          <ErrorBox error={accounts.error} />
          {accounts.data && (
            visible.length === 0 ? (
              <div className="card wallet-empty">
                <p className="muted">No accounts yet. Add one by hand, or link a bank to import them.</p>
                <button className="btn primary" onClick={() => setEditing('new')}>Add account</button>
              </div>
            ) : (
              <Wallet accounts={visible} indexOf={(a) => all.indexOf(a)} onAdd={() => setEditing('new')}
                summary={visible.length > 0 ? `${visible.length} account${visible.length === 1 ? '' : 's'} · ${money(total, visible[0].currency)} net` : ''} />
            )
          )}
        </section>
        <section className="acct-pane acct-detail-pane" inert={openId === null} aria-label="Account details">
          {shown && <AccountDetail account={shown} index={all.indexOf(shown)} onEdit={() => setEditing(shown)} onDelete={() => remove(shown)} />}
          {openId && accounts.data && !all.some((a) => a.id === openId) && (
            <div className="card"><p className="muted">That account doesn't exist anymore.</p><a href="#/accounts">Back to accounts</a></div>
          )}
        </section>
      </div>
      {editing && (
        <AccountForm account={editing === 'new' ? null : editing}
          onClose={() => setEditing(null)}
          onSaved={() => { setEditing(null); accounts.reload() }} />
      )}
    </div>
  )
}

// Cards stacked like a wallet: scrolling inside it brings the next card forward. Cards above
// show their top strip (name), cards below show their bottom strip (balance).
function Wallet({ accounts, indexOf, onAdd, summary }: {
  accounts: Account[]
  indexOf: (a: Account) => number
  onAdd: () => void
  summary: string
}) {
  const scroller = useRef<HTMLDivElement>(null)
  const [stage, setStage] = useState<HTMLDivElement | null>(null)
  const [box, setBox] = useState({ w: 420, h: 620 })
  const [focus, setFocus] = useState(0)
  const n = accounts.length
  const current = Math.min(n - 1, Math.round(focus))

  useLayoutEffect(() => {
    if (!stage) return
    const observer = new ResizeObserver(([e]) => setBox({ w: e.contentRect.width, h: e.contentRect.height }))
    observer.observe(stage)
    return () => observer.disconnect()
  }, [stage])

  // Bigger cards on taller screens (wallet height drives size), never wider than the column.
  const cardW = Math.min(box.w - 8, Math.max(300, Math.min(600, box.h * 0.6)))
  const cardH = cardW / 1.586
  // Up to 4 name strips above the front card and 5 balance strips below it; the strip
  // sizes shrink to fit short screens and the bottom bar always stays clear.
  const stripAbove = cardH < 220 ? 22 : 30
  const below = Math.min(5, n - 1)
  const barH = 96
  const baseTop = 4 * stripAbove + 36
  const room = box.h - barH - baseTop - cardH
  const stripBelow = Math.max(14, Math.min(48, room / Math.max(1, below)))
  // Spare height goes mostly below the stack, keeping it close to the title on tall screens.
  const top = baseTop + Math.max(0, room - below * stripBelow) * 0.3
  const scrollTo = (i: number, smooth = true) => scroller.current?.scrollTo({ top: i * STEP, behavior: smooth ? 'smooth' : 'auto' })

  return (
    <div className="wallet" ref={scroller} tabIndex={0} aria-label="Accounts. Scroll to browse."
      onScroll={(e) => setFocus(Math.min(n - 1, Math.max(0, e.currentTarget.scrollTop / STEP)))}>
      <div className="wallet-stage" ref={setStage}>
        {accounts.map((a, i) => {
          const d = i - focus
          if (d < -5 || d > 6) return null
          const y = d < 0 ? d * stripAbove : d * stripBelow
          const scale = 1 - Math.min(Math.abs(d), 6) * 0.045
          // Fade out past 4 strips above / 5 below instead of piling into the edges.
          const opacity = Math.max(0, Math.min(1, d < 0 ? 5 + d : 6 - d))
          return (
            <a key={a.id} href={`#/accounts/${a.id}`} className={`wallet-card${i === current ? ' focused' : ''}`}
              aria-label={`${a.name}, ${money(a.balance, a.currency)}. Open details.`}
              onClick={() => window.scrollTo({ top: 0, behavior: 'smooth' })}
              onFocus={() => i !== current && scrollTo(i)}
              style={{
                top, width: cardW, height: cardH,
                transform: `translateX(-50%) translateY(${y}px) scale(${scale})`,
                transformOrigin: d < 0 ? 'center top' : 'center bottom',
                zIndex: 100 - Math.round(Math.abs(d) * 10),
                opacity,
                visibility: opacity === 0 ? 'hidden' : undefined,
              }}>
              <AccountCard account={a} index={indexOf(a)} />
            </a>
          )
        })}
        <div className="wallet-bar">
          <button className="circle-btn" onClick={() => scrollTo(0)} disabled={current === 0} aria-label="Back to first card">
            <Icon name="chevronDown" size={18} />
          </button>
          <button className="wallet-add" onClick={onAdd}>
            <span className="circle-btn solid"><Icon name="plus" size={18} /></span>
            Add account
          </button>
          <span className="wallet-count small muted" aria-live="polite">{current + 1} / {n}</span>
        </div>
        <div className="wallet-summary small muted">{summary}</div>
      </div>
      <div style={{ height: (n - 1) * STEP }} aria-hidden="true" />
      {accounts.map((a, i) => <div key={a.id} className="wallet-snap" style={{ top: i * STEP }} aria-hidden="true" />)}
    </div>
  )
}

const RANGES = [{ months: 6, label: '6M' }, { months: 12, label: '1Y' }]

function AccountDetail({ account, index, onEdit, onDelete }: {
  account: Account
  index: number
  onEdit: () => void
  onDelete: () => void
}) {
  const { version } = useLive()
  const [range, setRange] = useState(6)
  const history = useAsync(() => api<{ asOf: string; balance: number }[]>(`/api/accounts/${account.id}/history?months=${range}`), [account.id, range, version])
  const txs = useAsync(() => api<Page<Transaction>>(`/api/transactions?accountId=${account.id}&size=8&page=0`), [account.id, version])
  const owed = isLiability(account)
  // Signed from this account's point of view: money in is positive.
  const signed = (t: Transaction) => (t.toAccountId === account.id ? t.amount : -t.amount)

  const facts: [string, string][] = [
    ['Type', label(account.subtype)],
    ['Institution', account.institution ?? '—'],
    ['Source', account.source === 'PLAID' ? 'Linked via Plaid' : 'Added by hand'],
    ['Currency', account.currency],
    ['Number', account.mask ? `•••• ${account.mask}` : '—'],
    ['Added', date(account.createdAt)],
    ['Status', account.archived ? 'Archived' : 'Active'],
  ]

  return (
    <>
      <PageTitle title={account.name} subtitle={[account.institution, label(account.subtype)].filter(Boolean).join(' · ').toLowerCase()}
        lead={<a href="#/accounts" className="circle-btn" aria-label="Back to accounts"><Icon name="chevronLeft" size={18} /></a>}>
        <a className="btn" href="#/transactions?new=1">Add transaction</a>
        <button className="btn" onClick={onEdit}>Edit</button>
        <button className="btn danger" onClick={onDelete}>Delete</button>
      </PageTitle>

      <div className="grid detail-grid">
        <div className="detail-card-col">
          <Tilt><div className="detail-card"><AccountCard account={account} index={index} /></div></Tilt>
          <dl className="facts">
            {facts.map(([k, v]) => <div key={k}><dt>{k}</dt><dd>{v}</dd></div>)}
          </dl>
        </div>
        <div className="card">
          <div className="card-head">
            <div>
              <div className="stat-label">{owed ? 'Amount owed' : 'Balance'}</div>
              <div className="stat-value">{money(owed ? Math.abs(account.balance) : account.balance, account.currency)}</div>
            </div>
            <div className="segmented" role="group" aria-label="Range">
              {RANGES.map((r) => <button key={r.months} aria-pressed={range === r.months} onClick={() => setRange(r.months)}>{r.label}</button>)}
            </div>
          </div>
          <ErrorBox error={history.error} />
          <LineChart currency={account.currency} ariaLabel={`${account.name} balance over time`}
            points={(history.data ?? []).map((p, i, all) => ({
              label: i === all.length - 1 ? 'Now' : monthLabel(p.asOf.slice(0, 7)),
              value: p.balance,
            }))} />
        </div>
      </div>

      <div className="card" style={{ marginTop: 18 }}>
        <div className="card-head"><h2>Recent activity</h2><a href="#/transactions" className="small more">All transactions<span aria-hidden="true">→</span></a></div>
        <ErrorBox error={txs.error} />
        {txs.data && txs.data.content.length === 0 && <p className="muted">No transactions on this account yet.</p>}
        {txs.data && txs.data.content.length > 0 && (
          <div className="table-wrap">
            <table>
              <tbody>
                {txs.data.content.map((t) => (
                  <tr key={t.id} className={t.status === 'REVERSED' ? 'reversed' : undefined}>
                    <td className="muted small">{date(t.occurredAt)}</td>
                    <td>{t.merchantName ?? t.description ?? label(t.type)}</td>
                    <td className="muted small hide-sm">{label(t.category ?? t.type)}</td>
                    <td className={`num ${signed(t) < 0 ? 'neg' : 'pos'}`}>{signed(t) > 0 ? '+' : '−'}{money(Math.abs(t.amount), t.currency)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
        {txs.data && txs.data.totalElements > txs.data.content.length && (
          <p className="small muted" style={{ marginBottom: 0 }}>Showing the latest {txs.data.content.length} of {txs.data.totalElements}.</p>
        )}
      </div>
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
  const isLiabilitySubtype = LIABILITY_SUBTYPES.includes(subtype)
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
            <Field label={isLiabilitySubtype ? 'Amount owed today' : 'Current balance'}>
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
