import { useEffect, useRef } from 'react'
import { getToken } from './api'

export interface LedgerEvent {
  type: string
  data: Record<string, unknown>
}

// Subscribes to ledger-service's Server-Sent Events stream. EventSource can't
// send an Authorization header, so this reads the stream with fetch instead,
// and reconnects with backoff when the connection drops.
export function useLedgerEvents(enabled: boolean, onEvent: (event: LedgerEvent) => void) {
  const handler = useRef(onEvent)
  useEffect(() => {
    handler.current = onEvent
  })

  useEffect(() => {
    if (!enabled) return
    const controller = new AbortController()
    let retryMs = 1000

    async function connect() {
      while (!controller.signal.aborted) {
        try {
          const response = await fetch('/api/events/stream', {
            headers: { Authorization: `Bearer ${getToken()}`, Accept: 'text/event-stream' },
            signal: controller.signal,
          })
          if (response.status === 401) return
          if (!response.ok || !response.body) throw new Error(`stream ${response.status}`)
          retryMs = 1000
          await readStream(response.body, (event) => handler.current(event))
        } catch {
          if (controller.signal.aborted) return
        }
        await new Promise((r) => setTimeout(r, retryMs))
        retryMs = Math.min(retryMs * 2, 30000)
      }
    }
    connect()
    return () => controller.abort()
  }, [enabled])
}

async function readStream(body: ReadableStream<Uint8Array>, emit: (e: LedgerEvent) => void) {
  const reader = body.getReader()
  const decoder = new TextDecoder()
  let buffer = ''
  for (;;) {
    const { value, done } = await reader.read()
    if (done) return
    buffer += decoder.decode(value, { stream: true }).replace(/\r\n/g, '\n')
    let boundary: number
    while ((boundary = buffer.indexOf('\n\n')) >= 0) {
      const block = buffer.slice(0, boundary)
      buffer = buffer.slice(boundary + 2)
      let type = 'message'
      const dataLines: string[] = []
      for (const line of block.split('\n')) {
        if (line.startsWith('event:')) type = line.slice(6).trim()
        else if (line.startsWith('data:')) dataLines.push(line.slice(5).trimStart())
      }
      if (dataLines.length === 0) continue // keep-alive comment
      try {
        emit({ type, data: JSON.parse(dataLines.join('\n')) })
      } catch {
        emit({ type, data: {} })
      }
    }
  }
}
