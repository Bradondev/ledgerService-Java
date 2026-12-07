import { useState } from 'react'
import { api } from '../lib/api'
import { useAuth } from '../lib/auth'
import { label, money, monthLabel } from '../lib/format'
import { useLive } from '../lib/live'
import type { BudgetProgress, NetWorthPoint, Summary } from '../lib/types'
import { useAsync } from '../lib/useAsync'
import { CashflowChart, DonutChart, LineChart } from '../components/Charts'
import { ErrorBox } from '../components/Modal'
import { BudgetMeter } from './BudgetsPage'

// Categorical order for spending slices; the 6th+ categories fold into "Other" (grey).
const CATEGORY_COLORS = ['var(--c-sky)', 'var(--c-indigo)', 'var(--c-green)', 'var(--c-orange)', 'var(--c-coral)']
const RANGES = [{ months: 6, label: '6M' }, { months: 12, label: '1Y' }]

export function Dashboard() {
  const { user } = useAuth()
  const { version, connected } = useLive()
  const currency = user?.baseCurrency ?? 'USD'
  const [range, setRange] = useState(12)

  const summary = useAsync(() => api<Summary>(`/api/summary?currency=${currency}&months=6`), [currency, version])
  const history = useAsync(() => api<NetWorthPoint[]>(`/api/summary/net-worth-history?currency=${currency}&months=${range}`), [currency, range, version])
  const budgets = useAsync(() => api<BudgetProgress[]>('/api/budgets'), [version])
  const s = summary.data

  const spending = s ? spendingSlices(s.monthSpendingByCategory) : []
  const saved = s ? Math.max(0, s.monthIncome - s.monthExpenses) : 0

  return (
    <>
      <div className="page-head">
        <div>
          <h1>Hi, {user?.displayName}</h1>
          <div className="small muted">Everything across your accounts, in {currency}</div>
        </div>
        {s?.fxRateDate && <span className="pill">FX rates · ECB {s.fxRateDate}</span>}
      </div>
      <ErrorBox error={summary.error} />
      {s && (
        <>
          <div className="grid hero">
            <div className="card hero-card">
              <div className="hero-top">
                <div>
                  <div className="stat-label">Net worth</div>
                  <div className="small muted">{s.accounts.length} account{s.accounts.length === 1 ? '' : 's'} · {s.institutions.length} institution{s.institutions.length === 1 ? '' : 's'}</div>
                </div>
                <span className="pill"><i style={{ background: connected ? 'var(--good)' : 'var(--text-muted)' }} />{connected ? 'Live' : 'Offline'}</span>
              </div>
              <div className="hero-amount">{money(s.netWorth, s.baseCurrency)}</div>
              <div className="hero-stats">
                <div><span className="small muted">Assets</span><strong>{money(s.totalAssets, s.baseCurrency)}</strong></div>
                <div><span className="small muted">Liabilities</span><strong>{money(s.totalLiabilities, s.baseCurrency)}</strong></div>
              </div>
            </div>
            <div className="card">
              <div className="card-head"><h2>{monthLabel(s.month)} so far</h2></div>
              <div className="month-tiles">
                <MonthTile color="var(--c-lime)" name="Income" value={money(s.monthIncome, s.baseCurrency)} />
                <MonthTile color="var(--c-coral)" name="Expenses" value={money(s.monthExpenses, s.baseCurrency)} />
                <MonthTile color="var(--c-orange)" name="Saved" value={money(saved, s.baseCurrency)} />
              </div>
            </div>
          </div>
          {s.unconvertedCurrencies.length > 0 && (
            <p className="small muted">Not included (no exchange rate): {s.unconvertedCurrencies.join(', ')}</p>
          )}

          <div className="grid cols-2" style={{ marginTop: 18 }}>
            <div className="card">
              <div className="card-head">
                <span className="pill"><i style={{ background: 'var(--c-coral)' }} />Expenses</span>
                <span className="small muted">{monthLabel(s.month)}</span>
              </div>
              {spending.length === 0 ? <p className="muted">No spending this month.</p> : (
                <DonutChart currency={s.baseCurrency} label={`Spending by category in ${monthLabel(s.month)}`} slices={spending} />
              )}
            </div>
            <div className="card">
              <div className="card-head">
                <span className="pill"><i style={{ background: 'var(--c-lime)' }} />Where income went</span>
                <span className="small muted">{monthLabel(s.month)}</span>
              </div>
              {s.monthIncome <= 0 ? <p className="muted">No income recorded this month.</p> : (
                <DonutChart currency={s.baseCurrency} label={`Share of ${monthLabel(s.month)} income spent and saved`} slices={[
                  { label: 'Saved', value: saved, color: 'var(--c-lime)' },
                  { label: 'Spent', value: Math.min(s.monthExpenses, s.monthIncome), color: 'var(--c-coral)' },
                ]} />
              )}
            </div>
          </div>

          <div className="grid cols-2" style={{ marginTop: 18 }}>
            <div className="card">
              <div className="card-head">
                <span className="pill"><i style={{ background: 'var(--series-line)' }} />Net worth</span>
                <div className="segmented" role="group" aria-label="Range">
                  {RANGES.map((r) => (
                    <button key={r.months} aria-pressed={range === r.months} onClick={() => setRange(r.months)}>{r.label}</button>
                  ))}
                </div>
              </div>
              <LineChart currency={s.baseCurrency}
                points={(history.data ?? []).map((p, i, all) => ({
                  label: i === all.length - 1 ? 'Now' : monthLabel(p.asOf.slice(0, 7)),
                  value: p.netWorth,
                }))} />
            </div>
            <div className="card">
              <div className="card-head"><h2>Cash flow</h2><span className="small muted">Last 6 months</span></div>
              <CashflowChart months={s.cashflow} currency={s.baseCurrency} />
            </div>
          </div>

          <div className="grid cols-2" style={{ marginTop: 18 }}>
            <div className="card">
              <h2>By institution</h2>
              {s.institutions.length === 0 ? <p className="muted">Add an account or link a bank to get started.</p> : (
                <table>
                  <tbody>
                    {s.institutions.map((i) => (
                      <tr key={i.institution}>
                        <td>{i.institution} <span className="small muted">· {i.accountCount} account{i.accountCount === 1 ? '' : 's'}</span></td>
                        <td className="num">{money(i.total, s.baseCurrency)}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              )}
            </div>
            <div className="card">
              <div className="card-head"><h2>Budgets this month</h2><a href="#/budgets" className="small">Manage</a></div>
              {budgets.data && budgets.data.length > 0 ? (
                <div className="grid" style={{ gap: 14 }}>
                  {budgets.data.map((b) => <BudgetMeter key={b.id} budget={b} />)}
                </div>
              ) : <p className="muted">No budgets yet. <a href="#/budgets">Set one up</a>.</p>}
            </div>
          </div>
        </>
      )}
    </>
  )
}

function MonthTile({ color, name, value }: { color: string; name: string; value: string }) {
  return (
    <div className="tile">
      <span className="legend" style={{ margin: 0 }}><span><i style={{ background: color }} />{name}</span></span>
      <strong>{value}</strong>
    </div>
  )
}

function spendingSlices(rows: { category: string; amount: number }[]) {
  const sorted = [...rows].filter((r) => r.amount > 0).sort((a, b) => b.amount - a.amount)
  const top = sorted.slice(0, CATEGORY_COLORS.length)
  const rest = sorted.slice(CATEGORY_COLORS.length).reduce((sum, r) => sum + r.amount, 0)
  const slices = top.map((r, i) => ({ label: label(r.category), value: r.amount, color: CATEGORY_COLORS[i] }))
  if (rest > 0) slices.push({ label: 'Other', value: rest, color: 'var(--c-grey)' })
  return slices
}
