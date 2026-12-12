import { useState } from 'react'
import { api } from '../lib/api'
import { dateTime } from '../lib/format'
import type { Insights } from '../lib/types'
import { useAsync } from '../lib/useAsync'
import { ErrorBox } from './Modal'
import { SwapText } from './Motion'

// AI insights from Claude. Loading the dashboard only reads the last result (free);
// Claude is called when the user presses Generate.
export function InsightsCard({ currency }: { currency: string }) {
  const latest = useAsync(() => api<Insights>('/api/insights'), [])
  const [fresh, setFresh] = useState<Insights | null>(null)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const data = fresh ?? latest.data

  async function generate() {
    setBusy(true)
    setError(null)
    try {
      setFresh(await api<Insights>(`/api/insights?currency=${currency}`, { method: 'POST' }))
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Could not generate insights')
    } finally {
      setBusy(false)
    }
  }

  if (!data) return null
  const has = data.headline !== null

  return (
    <section className="card insights" aria-busy={busy}>
      <div className="card-head">
        <h2><span className="ai-dot" aria-hidden="true" />AI insights</h2>
        {data.configured && (
          <button className="btn" onClick={generate} disabled={busy}>
            <SwapText>{busy ? 'Thinking…' : has ? 'Refresh' : 'Generate'}</SwapText>
          </button>
        )}
      </div>
      <ErrorBox error={error ?? latest.error} />
      {!data.configured && (
        <p className="muted" style={{ margin: 0 }}>Off: the server has no Claude API key (<code>ANTHROPIC_API_KEY</code>).</p>
      )}
      {data.configured && !has && !busy && (
        <p className="muted" style={{ margin: 0 }}>Ask Claude to read this month's numbers and point out what stands out.</p>
      )}
      {busy && (
        <div className="insights-thinking" aria-live="polite">
          <p className="shimmer-text">Claude is reading this month's numbers…</p>
          <div className="sk sk-line" style={{ width: '70%' }} />
          <div className="sk sk-line" style={{ width: '90%' }} />
          <div className="sk sk-line" style={{ width: '55%' }} />
        </div>
      )}
      {has && !busy && (
        // Keyed on the generation time so each new answer replays the line-by-line reveal.
        <div key={data.generatedAt}>
          <p className="insights-headline reveal-up">{data.headline}</p>
          <ul className="insights-list">
            {data.insights.map((text, i) => (
              <li key={i} className="reveal-up" style={{ animationDelay: `${120 + i * 110}ms` }}>{text}</li>
            ))}
          </ul>
        </div>
      )}
      {data.configured && (
        <p className="small muted" style={{ marginBottom: 0 }}>
          {has && `Generated ${dateTime(data.generatedAt)} by Claude (${data.model}). `}
          Only totals are sent (no account names or transactions). Not financial advice.
        </p>
      )}
    </section>
  )
}
