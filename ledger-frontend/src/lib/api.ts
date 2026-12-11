// Thin fetch wrapper. Both services sit behind the same origin (/api/...):
// the Vite dev server and nginx route auth/user paths to user-service and
// everything else to ledger-service.

const TOKEN_KEY = 'ledger.token'

export class ApiError extends Error {
  readonly status: number

  constructor(status: number, message: string) {
    super(message)
    this.status = status
  }
}

export function getToken(): string | null {
  try {
    return localStorage.getItem(TOKEN_KEY)
  } catch {
    return null
  }
}

export function setToken(token: string | null) {
  try {
    if (token) localStorage.setItem(TOKEN_KEY, token)
    else localStorage.removeItem(TOKEN_KEY)
  } catch {
    // Storage unavailable (private mode); the session just won't persist.
  }
}

let onUnauthorized: () => void = () => {}
export function setUnauthorizedHandler(handler: () => void) {
  onUnauthorized = handler
}

export async function api<T>(path: string, init: RequestInit & { json?: unknown } = {}): Promise<T> {
  const headers = new Headers(init.headers)
  const token = getToken()
  if (token) headers.set('Authorization', `Bearer ${token}`)
  let body = init.body
  if (init.json !== undefined) {
    headers.set('Content-Type', 'application/json')
    body = JSON.stringify(init.json)
  }

  const response = await fetch(path, { ...init, headers, body })
  if (response.status === 401 && token) {
    onUnauthorized()
  }
  if (!response.ok) {
    let message = response.statusText || `Request failed (${response.status})`
    try {
      const error = await response.json()
      if (error?.message) message = error.message
    } catch {
      // Non-JSON error body.
    }
    throw new ApiError(response.status, message)
  }
  if (response.status === 204) return undefined as T
  const type = response.headers.get('Content-Type') ?? ''
  return (type.includes('json') ? response.json() : response.text()) as Promise<T>
}

export async function downloadFile(path: string, filename: string) {
  const text = await api<string>(path)
  const url = URL.createObjectURL(new Blob([text], { type: 'text/csv' }))
  const a = document.createElement('a')
  a.href = url
  a.download = filename
  a.click()
  URL.revokeObjectURL(url)
}
