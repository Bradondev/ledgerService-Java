import { useCallback, useEffect, useRef, useState } from 'react'

// Loads data on mount and whenever `deps` change; `reload` re-runs it
// (used when a live event says the data changed). `deps` must be
// JSON-serializable (ids, query strings, version counters).
export function useAsync<T>(load: () => Promise<T>, deps: unknown[]) {
  const [data, setData] = useState<T | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [version, setVersion] = useState(0)
  const loadRef = useRef(load)
  useEffect(() => {
    loadRef.current = load
  })

  const key = JSON.stringify(deps)
  useEffect(() => {
    let cancelled = false
    loadRef.current().then(
      (value) => {
        if (!cancelled) {
          setData(value)
          setError(null)
        }
      },
      (e: unknown) => {
        if (!cancelled) setError(e instanceof Error ? e.message : String(e))
      },
    )
    return () => {
      cancelled = true
    }
  }, [key, version])

  const reload = useCallback(() => setVersion((v) => v + 1), [])
  return { data, error, reload }
}
