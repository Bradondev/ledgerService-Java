import { createContext, useContext } from 'react'

// Bumps whenever a live event arrives; pages add it to their data-loading
// deps so they re-fetch automatically.
export interface LiveState {
  version: number
  connected: boolean
  notify: (message: string, kind?: ToastKind) => void
}

export type ToastKind = 'success' | 'error' | 'info'

export const LiveContext = createContext<LiveState>({ version: 0, connected: false, notify: () => {} })

export function useLive() {
  return useContext(LiveContext)
}
