import { useState } from 'react'
import { api } from '../lib/api'
import { useAuth } from '../lib/auth'
import { label, monthLabel } from '../lib/format'
import { useLive } from '../lib/live'
import type { BudgetProgress, NetWorthPoint, Summary } from '../lib/types'
import { useAsync } from '../lib/useAsync'
import { DonutChart, LineChart } from '../components/Charts'
import { ErrorBox } from '../components/Modal'
import { PageTitle } from '../components/PageTitle'
import { InsightsCard } from '../components/InsightsCard'
import { AnimatedMoney } from '../components/Motion'
import { BudgetMeter } from './BudgetsPage'

// Kept deliberately small: one overview card, AI insights, then spending and budgets. Account and
// transaction detail live on their own pages.

// Categorical order for spending slices; the 5th+ categories fold into "Other" (grey).
const CATEGORY_COLORS = ['var(--c-sky)', 'var(--c-indigo)', 'var(--c-green)', 'var(--c-orange)']
const RANGES = [{ months: 6, label: '6M' }, { months: 12, label: '1Y' }]
const BUDGETS_SHOWN = 4

export function Dashboard() {
  const { user } = useAuth()
  const { version } = useLive()
  const currency = user?.baseCurrency ?? 'USD'
  const [range, setRange] = useState(12)

  const summary = useAsync(() => api<Summary>(`/api/summary?currency=${currency}&months=6`), [currency, version])
  const history = useAsync(() => api<NetWorthPoint[]>(`/api/summary/net-worth-history?currency=${currency}&months=${range}`), [currency, range, version])
  const budgets = useAsync(() => api<BudgetProgress[]>('/api/budgets'), [version])
  const s = summary.data

  const spending = s ? spendingSlices(s.monthSpendingByCategory) : []
  const saved = s ? s.monthIncome - s.monthExpenses : 0
  // Most-used budgets first, so anything near or over its limit is what you see.
  const topBudgets = [...(budgets.data ?? [])].sort((a, b) => b.percentUsed - a.percentUsed).slice(0, BUDGETS_SHOWN)

  return (
    <>
      <PageTitle title={`Hi, ${user?.displayName ?? 'there'}`} subtitle={`here's your money in ${currency}`} />
      <ErrorBox error={summary.error} />
      {!s && !summary.error && <DashboardSkeleton />}
      {s && (
        <div className="dash reveal">
          <section className="card overview">
            <div className="overview-top">
              <div>
                <div className="stat-label">Net worth</div>
                <div className="hero-amount"><AnimatedMoney value={s.netWorth} currency={s.baseCurrency} /></div>
                {s.unconvertedCurrencies.length > 0 && (
                  <div className="small muted">Not included (no exchange rate): {s.unconvertedCurrencies.join(', ')}</div>
                )}
              </div>
              <dl className="month-stats" aria-label={`${monthLabel(s.month)} so far`}>
                <div><dt>Income</dt><dd className="pos"><AnimatedMoney value={s.monthIncome} currency={s.baseCurrency} /></dd></div>
                <div><dt>Spent</dt><dd><AnimatedMoney value={s.monthExpenses} currency={s.baseCurrency} /></dd></div>
                <div><dt>Saved</dt><dd className={saved < 0 ? 'neg' : undefined}><AnimatedMoney value={saved} currency={s.baseCurrency} /></dd></div>
              </dl>
            </div>
            <div className="card-head overview-chart-head">
              <span className="small muted">Net worth over time</span>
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
          </section>

          <InsightsCard currency={s.baseCurrency} />

          <div className="grid cols-2">
            <section className="card">
              <div className="card-head"><h2>Spending in {monthLabel(s.month)}</h2><a href="#/transactions" className="small more">Transactions<span aria-hidden="true">→</span></a></div>
              {spending.length === 0 ? <p className="muted">No spending this month.</p> : (
                <DonutChart currency={s.baseCurrency} label={`Spending by category in ${monthLabel(s.month)}`} slices={spending} />
              )}
            </section>
            <section className="card">
              <div className="card-head"><h2>Budgets</h2><a href="#/budgets" className="small more">{(budgets.data?.length ?? 0) > BUDGETS_SHOWN ? 'See all' : 'Manage'}<span aria-hidden="true">→</span></a></div>
              {topBudgets.length > 0 ? (
                <div className="grid" style={{ gap: 16 }}>
                  {topBudgets.map((b) => <BudgetMeter key={b.id} budget={b} />)}
                </div>
              ) : <p className="muted">No budgets yet. <a href="#/budgets">Set one up</a>.</p>}
            </section>
          </div>
        </div>
      )}
    </>
  )
}

// Grey placeholders in the dashboard's shape while the summary loads.
function DashboardSkeleton() {
  return (
    <div className="dash" aria-busy="true" aria-label="Loading your dashboard">
      <section className="card overview">
        <div className="sk sk-line" style={{ width: 90 }} />
        <div className="sk sk-hero" />
        <div className="sk sk-chart" />
      </section>
      <div className="grid cols-2">
        <section className="card"><div className="sk sk-line" style={{ width: 160 }} /><div className="sk sk-block" /></section>
        <section className="card"><div className="sk sk-line" style={{ width: 120 }} /><div className="sk sk-block" /></section>
      </div>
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
