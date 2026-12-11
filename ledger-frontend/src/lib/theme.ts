import { useEffect, useState } from 'react'

export type Theme = 'light' | 'dark'

const KEY = 'ledger.theme'

// The inline script in index.html sets data-theme before first paint, so read it back from there.
function initialTheme(): Theme {
  const set = document.documentElement.dataset.theme
  if (set === 'light' || set === 'dark') return set
  return window.matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light'
}

export function useTheme() {
  const [theme, setTheme] = useState<Theme>(initialTheme)

  useEffect(() => {
    document.documentElement.dataset.theme = theme
    try {
      localStorage.setItem(KEY, theme)
    } catch {
      // Storage blocked (private mode): the theme just won't persist.
    }
  }, [theme])

  return { theme, toggle: () => setTheme((t) => (t === 'dark' ? 'light' : 'dark')) }
}

// Per-browser UI preference (sidebar collapsed, etc.), tolerant of blocked storage.
export function usePersistentFlag(key: string, fallback: boolean) {
  const [value, setValue] = useState(() => {
    try {
      const v = localStorage.getItem(key)
      return v === null ? fallback : v === '1'
    } catch {
      return fallback
    }
  })
  useEffect(() => {
    try {
      localStorage.setItem(key, value ? '1' : '0')
    } catch {
      // ignore
    }
  }, [key, value])
  return [value, setValue] as const
}
