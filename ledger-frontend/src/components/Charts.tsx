import { useState } from 'react'
import { compactMoney, money, monthLabel } from '../lib/format'

// Hand-rolled SVG charts (no chart library). Conventions: thin marks, 4px
// rounded bar ends anchored to the baseline, 2px lines, recessive grid,
// one y-axis, and a hover tooltip on every mark.

const W = 600
const PAD = { top: 12, right: 12, bottom: 26, left: 56 }

function niceTicks(min: number, max: number, count = 4) {
  if (min === max) max = min + 1
  const span = max - min
  const step = Math.pow(10, Math.floor(Math.log10(span / count)))
  const err = (span / count) / step
  const nice = step * (err >= 7.5 ? 10 : err >= 3.5 ? 5 : err >= 1.5 ? 2 : 1)
  // First tick at or below min, last tick at or above max, so no mark overshoots the frame.
  const ticks: number[] = []
  for (let v = Math.floor(min / nice) * nice; ; v += nice) {
    ticks.push(Number(v.toFixed(6)))
    if (v >= max - 1e-9) break
  }
  return ticks
}

interface Tip { x: number; y: number; content: React.ReactNode }

function Tooltip({ tip }: { tip: Tip | null }) {
  if (!tip) return null
  return <div className="tooltip" style={{ left: `${tip.x}%`, top: `${tip.y}%` }}>{tip.content}</div>
}

// Single-series line (net worth over time). The title names the series, so no legend.
export function LineChart({ points, currency, height = 220 }: {
  points: { label: string; value: number }[]
  currency: string
  height?: number
}) {
  const [hover, setHover] = useState<number | null>(null)
  if (points.length === 0) return <p className="muted">No data yet.</p>
  const values = points.map((p) => p.value)
  const ticks = niceTicks(Math.min(0, ...values), Math.max(0, ...values))
  const lo = ticks[0], hi = ticks[ticks.length - 1]
  const plotW = W - PAD.left - PAD.right, plotH = height - PAD.top - PAD.bottom
  const x = (i: number) => PAD.left + (points.length === 1 ? plotW / 2 : (i / (points.length - 1)) * plotW)
  const y = (v: number) => PAD.top + plotH - ((v - lo) / (hi - lo)) * plotH
  const path = points.map((p, i) => `${i ? 'L' : 'M'}${x(i)},${y(p.value)}`).join(' ')
  const tip: Tip | null = hover === null ? null : {
    x: (x(hover) / W) * 100, y: (y(points[hover].value) / height) * 100,
    content: <>{points[hover].label}: <b>{money(points[hover].value, currency)}</b></>,
  }

  return (
    <div className="chart" onMouseLeave={() => setHover(null)}>
      <svg viewBox={`0 0 ${W} ${height}`} role="img" aria-label="Net worth over time">
        {ticks.map((t) => (
          <g key={t}>
            <line x1={PAD.left} x2={W - PAD.right} y1={y(t)} y2={y(t)} stroke="var(--grid)" strokeWidth={t === 0 ? 1.5 : 1} />
            <text x={PAD.left - 8} y={y(t) + 4} textAnchor="end">{compactMoney(t, currency)}</text>
          </g>
        ))}
        {points.map((p, i) => <text key={i} x={x(i)} y={height - 6} textAnchor="middle">{p.label}</text>)}
        <path d={path} fill="none" stroke="var(--series-1)" strokeWidth={2} strokeLinejoin="round" />
        {hover !== null && (
          <>
            <line x1={x(hover)} x2={x(hover)} y1={PAD.top} y2={PAD.top + plotH} stroke="var(--text-muted)" strokeDasharray="3 3" />
            <circle cx={x(hover)} cy={y(points[hover].value)} r={5} fill="var(--series-1)" stroke="var(--surface-1)" strokeWidth={2} />
          </>
        )}
        {points.map((_, i) => (
          <rect key={i} x={x(i) - plotW / Math.max(points.length - 1, 1) / 2} y={PAD.top} height={plotH}
            width={plotW / Math.max(points.length - 1, 1)} fill="transparent" onMouseEnter={() => setHover(i)} />
        ))}
      </svg>
      <Tooltip tip={tip} />
    </div>
  )
}

// Income vs expenses per month: two series, legend + direct tooltip.
export function CashflowChart({ months, currency, height = 220 }: {
  months: { month: string; income: number; expenses: number }[]
  currency: string
  height?: number
}) {
  const [hover, setHover] = useState<number | null>(null)
  const ticks = niceTicks(0, Math.max(1, ...months.flatMap((m) => [m.income, m.expenses])))
  const hi = ticks[ticks.length - 1]
  const plotW = W - PAD.left - PAD.right, plotH = height - PAD.top - PAD.bottom
  const band = plotW / months.length
  const barW = Math.min(22, (band - 14) / 2)
  const y = (v: number) => PAD.top + plotH - (v / hi) * plotH
  const bar = (cx: number, v: number, color: string) => {
    const top = y(v), h = PAD.top + plotH - top
    if (h <= 0) return null
    const r = Math.min(4, h, barW / 2)
    // Rounded top, square bottom anchored to the baseline.
    return <path d={`M${cx},${top + h} V${top + r} q0,-${r} ${r},-${r} H${cx + barW - r} q${r},0 ${r},${r} V${top + h} Z`} fill={color} />
  }
  const tip: Tip | null = hover === null ? null : {
    x: ((PAD.left + band * hover + band / 2) / W) * 100,
    y: (y(Math.max(months[hover].income, months[hover].expenses)) / height) * 100,
    content: <>{monthLabel(months[hover].month)} · in <b>{money(months[hover].income, currency)}</b> · out <b>{money(months[hover].expenses, currency)}</b></>,
  }

  return (
    <div className="chart" onMouseLeave={() => setHover(null)}>
      <div className="legend">
        <span><i style={{ background: 'var(--series-1)' }} />Income</span>
        <span><i style={{ background: 'var(--series-2)' }} />Expenses</span>
      </div>
      <svg viewBox={`0 0 ${W} ${height}`} role="img" aria-label="Income and expenses by month">
        {ticks.map((t) => (
          <g key={t}>
            <line x1={PAD.left} x2={W - PAD.right} y1={y(t)} y2={y(t)} stroke="var(--grid)" />
            <text x={PAD.left - 8} y={y(t) + 4} textAnchor="end">{compactMoney(t, currency)}</text>
          </g>
        ))}
        {months.map((m, i) => {
          const start = PAD.left + band * i + (band - barW * 2 - 2) / 2
          return (
            <g key={m.month} onMouseEnter={() => setHover(i)}>
              <rect x={PAD.left + band * i} y={PAD.top} width={band} height={plotH} fill={hover === i ? 'var(--surface-2)' : 'transparent'} />
              {bar(start, m.income, 'var(--series-1)')}
              {bar(start + barW + 2, m.expenses, 'var(--series-2)')}
              <text x={PAD.left + band * i + band / 2} y={height - 6} textAnchor="middle">{monthLabel(m.month)}</text>
            </g>
          )
        })}
      </svg>
      <Tooltip tip={tip} />
    </div>
  )
}

// Ranked magnitudes (spending by category): one hue, direct value labels.
export function HBarChart({ rows, currency }: { rows: { label: string; value: number }[]; currency: string }) {
  if (rows.length === 0) return <p className="muted">No spending this month.</p>
  const max = Math.max(...rows.map((r) => r.value))
  return (
    <div>
      {rows.map((r) => (
        <div key={r.label} title={`${r.label}: ${money(r.value, currency)}`} style={{ display: 'grid', gridTemplateColumns: '130px 1fr auto', gap: 10, alignItems: 'center', marginBottom: 8 }}>
          <span className="small" style={{ color: 'var(--text-secondary)', overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>{r.label}</span>
          <div style={{ height: 10 }}>
            <div style={{ width: `${Math.max(2, (r.value / max) * 100)}%`, height: '100%', background: 'var(--seq-bar)', borderRadius: '0 4px 4px 0' }} />
          </div>
          <span className="small num">{money(r.value, currency)}</span>
        </div>
      ))}
    </div>
  )
}
