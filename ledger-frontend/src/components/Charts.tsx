import { useId, useLayoutEffect, useState } from 'react'
import { compactMoney, money, monthLabel } from '../lib/format'

// Hand-rolled SVG charts (no chart library). Conventions: thin marks, 4px
// rounded bar ends anchored to the baseline, 2px lines, recessive grid,
// one y-axis, and a hover tooltip on every mark.

const DEFAULT_W = 600

// Draw at the container's real pixel width so axis text stays 11px on phones instead of
// shrinking with a scaled-down viewBox.
function useChartWidth() {
  // Callback ref: the chart div may mount after a "no data" placeholder, so watch for it.
  const [el, setEl] = useState<HTMLDivElement | null>(null)
  const [width, setWidth] = useState(DEFAULT_W)
  useLayoutEffect(() => {
    if (!el) return
    const observer = new ResizeObserver(([entry]) => setWidth(Math.max(240, Math.round(entry.contentRect.width))))
    observer.observe(el)
    return () => observer.disconnect()
  }, [el])
  return [setEl, width] as const
}

// Height grows with width (200-340px) so wide screens get proportionate charts.
const autoHeight = (width: number) => Math.round(Math.min(340, Math.max(200, width * 0.4)))

// Every k-th x label so ~36px labels never overlap.
const labelStep = (count: number, plotW: number) => Math.max(1, Math.ceil((count * 36) / plotW))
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

// Catmull-Rom spline through the points, as cubic Beziers, for the soft curve in the design.
function smoothPath(pts: [number, number][]) {
  if (pts.length < 3) return pts.map(([px, py], i) => `${i ? 'L' : 'M'}${px},${py}`).join(' ')
  let d = `M${pts[0][0]},${pts[0][1]}`
  for (let i = 0; i < pts.length - 1; i++) {
    const p0 = pts[i - 1] ?? pts[i], p1 = pts[i], p2 = pts[i + 1], p3 = pts[i + 2] ?? p2
    const c1 = [p1[0] + (p2[0] - p0[0]) / 6, p1[1] + (p2[1] - p0[1]) / 6]
    const c2 = [p2[0] - (p3[0] - p1[0]) / 6, p2[1] - (p3[1] - p1[1]) / 6]
    d += ` C${c1[0]},${c1[1]} ${c2[0]},${c2[1]} ${p2[0]},${p2[1]}`
  }
  return d
}

// Single-series line (net worth over time). The title names the series, so no legend.
export function LineChart({ points, currency, height: fixedHeight, ariaLabel = 'Net worth over time' }: {
  points: { label: string; value: number }[]
  currency: string
  height?: number
  ariaLabel?: string
}) {
  const [hover, setHover] = useState<number | null>(null)
  const gradId = useId()
  const [ref, W] = useChartWidth()
  const height = fixedHeight ?? autoHeight(W)
  if (points.length === 0) return <p className="muted">No data yet.</p>
  const values = points.map((p) => p.value)
  const ticks = niceTicks(Math.min(0, ...values), Math.max(0, ...values))
  const lo = ticks[0], hi = ticks[ticks.length - 1]
  const plotW = W - PAD.left - PAD.right, plotH = height - PAD.top - PAD.bottom
  const x = (i: number) => PAD.left + (points.length === 1 ? plotW / 2 : (i / (points.length - 1)) * plotW)
  const y = (v: number) => PAD.top + plotH - ((v - lo) / (hi - lo)) * plotH
  const path = smoothPath(points.map((p, i) => [x(i), y(p.value)]))
  const baseline = y(Math.max(lo, Math.min(0, hi)))
  const area = `${path} L${x(points.length - 1)},${baseline} L${x(0)},${baseline} Z`
  const last = points[points.length - 1]
  const pillText = compactMoney(last.value, currency)
  const pillW = pillText.length * 7.4 + 18
  const tip: Tip | null = hover === null ? null : {
    x: (x(hover) / W) * 100, y: (y(points[hover].value) / height) * 100,
    content: <>{points[hover].label}: <b>{money(points[hover].value, currency)}</b></>,
  }

  return (
    <div className="chart" ref={ref} onMouseLeave={() => setHover(null)}>
      <svg viewBox={`0 0 ${W} ${height}`} role="img" aria-label={ariaLabel}>
        {ticks.map((t) => (
          <g key={t}>
            <line x1={PAD.left} x2={W - PAD.right} y1={y(t)} y2={y(t)} stroke="var(--grid)" strokeWidth={t === 0 ? 1.5 : 1} />
            <text x={PAD.left - 8} y={y(t) + 4} textAnchor="end">{compactMoney(t, currency)}</text>
          </g>
        ))}
        {points.map((p, i) => {
          const step = labelStep(points.length, plotW)
          // Keep the last label ("Now") and every step-th one counting back from it.
          return (points.length - 1 - i) % step === 0 && <text key={i} x={x(i)} y={height - 6} textAnchor="middle">{p.label}</text>
        })}
        <defs>
          <linearGradient id={gradId} x1="0" y1="0" x2="0" y2="1">
            <stop offset="0%" stopColor="var(--series-line)" stopOpacity={0.22} />
            <stop offset="100%" stopColor="var(--series-line)" stopOpacity={0} />
          </linearGradient>
        </defs>
        <path d={area} fill={`url(#${gradId})`} />
        <path d={path} fill="none" stroke="var(--series-line)" strokeWidth={3} strokeLinecap="round" strokeLinejoin="round" />
        {hover !== null && (
          <>
            <line x1={x(hover)} x2={x(hover)} y1={PAD.top} y2={PAD.top + plotH} stroke="var(--text-muted)" strokeDasharray="3 3" />
            <circle cx={x(hover)} cy={y(points[hover].value)} r={5} fill="var(--series-line)" stroke="var(--surface-1)" strokeWidth={2} />
          </>
        )}
        {hover === null && (
          <g>
            <circle cx={x(points.length - 1)} cy={y(last.value)} r={4.5} fill="var(--series-line)" stroke="var(--surface-1)" strokeWidth={2} />
            <rect className="end-pill" x={Math.min(x(points.length - 1) - pillW / 2, W - pillW)} y={y(last.value) - 34} width={pillW} height={22} rx={11} />
            <text className="end-pill-text" x={Math.min(x(points.length - 1), W - pillW / 2)} y={y(last.value) - 19} textAnchor="middle">{pillText}</text>
          </g>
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
export function CashflowChart({ months, currency, height: fixedHeight }: {
  months: { month: string; income: number; expenses: number }[]
  currency: string
  height?: number
}) {
  const [hover, setHover] = useState<number | null>(null)
  const [ref, W] = useChartWidth()
  const height = fixedHeight ?? autoHeight(W)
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
    <div className="chart" ref={ref} onMouseLeave={() => setHover(null)}>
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
              {(months.length - 1 - i) % labelStep(months.length, plotW) === 0 &&
                <text x={PAD.left + band * i + band / 2} y={height - 6} textAnchor="middle">{monthLabel(m.month)}</text>}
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

// Part-to-whole ring with rounded, gapped segments (as in the reference). The centre shows the
// hovered slice, or the largest one by default; the legend doubles as the hover target.
export function DonutChart({ slices, currency, label: ariaLabel }: {
  slices: { label: string; value: number; color: string }[]
  currency: string
  label: string
}) {
  const [hover, setHover] = useState<number | null>(null)
  const shown = slices.filter((s) => s.value > 0)
  const total = shown.reduce((sum, s) => sum + s.value, 0)
  if (total <= 0) return <p className="muted">Nothing to show yet.</p>

  const size = 200, stroke = 22, r = (size - stroke) / 2, c = 2 * Math.PI * r
  // Gap between segments, plus room for the round caps that extend past each end.
  const gap = shown.length > 1 ? stroke + 6 : 0
  const pct = (v: number) => Math.round((v / total) * 100)
  const focus = hover ?? shown.reduce((best, s, i) => (s.value > shown[best].value ? i : best), 0)
  const lengths = shown.map((s) => (s.value / total) * c)
  const starts = lengths.map((_, i) => lengths.slice(0, i).reduce((a, b) => a + b, 0))

  return (
    <div className="donut-wrap" onMouseLeave={() => setHover(null)}>
      <div className="donut">
        <svg viewBox={`0 0 ${size} ${size}`} role="img" aria-label={ariaLabel}>
          <g transform={`rotate(-90 ${size / 2} ${size / 2})`}>
            {shown.map((s, i) => {
              const visible = Math.max(0.01, lengths[i] - gap)
              return (
                <circle key={s.label} className="donut-segment" cx={size / 2} cy={size / 2} r={r} fill="none"
                  stroke={s.color} strokeWidth={stroke} strokeLinecap={shown.length > 1 ? 'round' : 'butt'}
                  strokeDasharray={`${visible} ${c - visible}`} strokeDashoffset={-(starts[i] + gap / 2)}
                  opacity={hover === null || hover === i ? 1 : 0.35} onMouseEnter={() => setHover(i)} />
              )
            })}
          </g>
        </svg>
        <div className="donut-center">
          <strong style={{ color: shown[focus].color }}>{pct(shown[focus].value)}%</strong>
          <span>{shown[focus].label}</span>
        </div>
      </div>
      <ul className="donut-legend">
        {shown.map((s, i) => (
          <li key={s.label} className={hover === i ? 'hot' : undefined} onMouseEnter={() => setHover(i)}
            title={`${s.label}: ${money(s.value, currency)}`}>
            <i style={{ background: s.color }} />
            <span className="lbl">{s.label}</span>
            <b>{pct(s.value)}%</b>
          </li>
        ))}
      </ul>
    </div>
  )
}
