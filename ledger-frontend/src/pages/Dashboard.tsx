import { api } from '../lib/api'
import { useAuth } from '../lib/auth'
import { label, money, monthLabel } from '../lib/format'
import { useLive } from '../lib/live'
import type { BudgetProgress, NetWorthPoint, Summary } from '../lib/types'
import { useAsync } from '../lib/useAsync'
import { CashflowChart, HBarChart, LineChart } from '../components/Charts'
import { ErrorBox } from '../components/Modal'
import { BudgetMeter } from './BudgetsPage'

export function Dashboard() {
  const { user } = useAuth()
  const { version } = useLive()
  const currency = user?.baseCurrency ?? 'USD'

  const summary = useAsync(() => api<Summary>(`/api/summary?currency=${currency}&months=6`), [currency, version])
  const history = useAsync(() => api<NetWorthPoint[]>(`/api/summary/net-worth-history?currency=${currency}&months=12`), [currency, version])
  const budgets = useAsync(() => api<BudgetProgress[]>('/api/budgets'), [version])
  const s = summary.data

  return (
    <>
      <div className="page-head">
        <h1>Hi, {user?.displayName}</h1>
        {s?.fxRateDate && <span className="small muted">FX rates from ECB · {s.fxRateDate}</span>}
      </div>
      <ErrorBox error={summary.error} />
      {s && (
        <>
          <div className="grid cols-3">
            <div className="card">
              <div className="stat-label">Net worth</div>
              <div className="stat-value">{money(s.netWorth, s.baseCurrency)}</div>
            </div>
            <div className="card">
              <div className="stat-label">Assets</div>
              <div className="stat-value">{money(s.totalAssets, s.baseCurrency)}</div>
            </div>
            <div className="card">
              <div className="stat-label">Liabilities</div>
              <div className="stat-value">{money(s.totalLiabilities, s.baseCurrency)}</div>
            </div>
          </div>
          {s.unconvertedCurrencies.length > 0 && (
            <p className="small muted">Not included (no exchange rate): {s.unconvertedCurrencies.join(', ')}</p>
          )}

          <div className="grid cols-2" style={{ marginTop: 16 }}>
            <div className="card">
              <h2>Net worth, last 12 months</h2>
              <LineChart currency={s.baseCurrency}
                points={(history.data ?? []).map((p, i, all) => ({
                  label: i === all.length - 1 ? 'Now' : monthLabel(p.asOf.slice(0, 7)),
                  value: p.netWorth,
                }))} />
            </div>
            <div className="card">
              <h2>Cash flow</h2>
              <CashflowChart months={s.cashflow} currency={s.baseCurrency} />
            </div>
          </div>

          <div className="grid cols-2" style={{ marginTop: 16 }}>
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
              <h2>Spending in {monthLabel(s.month)}</h2>
              <HBarChart currency={s.baseCurrency}
                rows={s.monthSpendingByCategory.map((c) => ({ label: label(c.category), value: c.amount }))} />
              <p className="small muted" style={{ marginBottom: 0 }}>
                In {money(s.monthIncome, s.baseCurrency)} · Out {money(s.monthExpenses, s.baseCurrency)}
              </p>
            </div>
          </div>

          {budgets.data && budgets.data.length > 0 && (
            <div className="card" style={{ marginTop: 16 }}>
              <h2>Budgets this month</h2>
              <div className="grid cols-3">
                {budgets.data.map((b) => <BudgetMeter key={b.id} budget={b} />)}
              </div>
            </div>
          )}
        </>
      )}
    </>
  )
}
