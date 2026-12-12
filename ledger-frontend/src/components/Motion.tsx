import { useEffect, useRef, useState } from 'react'
import { money } from '../lib/format'
import { prefersReducedMotion } from '../lib/motion'

// Small motion helpers. All of them fall back to a plain render when the user
// asks the OS for reduced motion.

// Counts from the previous value to the new one (ease-out, ~0.7 s) and pops when
// the value changes, e.g. when a live update moves net worth.
export function AnimatedMoney({ value, currency }: { value: number; currency: string }) {
  // Starts from zero so the first load counts up too (unless motion is reduced).
  const [shown, setShown] = useState(() => (prefersReducedMotion() ? value : 0))
  const from = useRef(0)

  useEffect(() => {
    const start = from.current
    const duration = prefersReducedMotion() || start === value ? 0 : 700
    const t0 = performance.now()
    let frame = requestAnimationFrame(function step(now) {
      const p = duration === 0 ? 1 : Math.min(1, (now - t0) / duration)
      const eased = 1 - Math.pow(1 - p, 3)
      setShown(start + (value - start) * eased)
      if (p < 1) frame = requestAnimationFrame(step)
      else from.current = value
    })
    return () => cancelAnimationFrame(frame)
  }, [value])

  // Keyed on the target value so the pop replays on every change, not every frame.
  return <span key={value} className="num-pop">{money(Math.round(shown * 100) / 100, currency)}</span>
}

// Slides the new label in whenever the text changes ("Save" -> "Saved").
export function SwapText({ children }: { children: string }) {
  return <span key={children} className="swap-text">{children}</span>
}

// Tilts its child toward the cursor in 3D and settles back when the pointer leaves.
export function Tilt({ children, max = 10 }: { children: React.ReactNode; max?: number }) {
  const ref = useRef<HTMLDivElement>(null)

  function move(e: React.PointerEvent) {
    const el = ref.current
    if (!el || e.pointerType !== 'mouse' || prefersReducedMotion()) return
    const r = el.getBoundingClientRect()
    const x = (e.clientX - r.left) / r.width - 0.5
    const y = (e.clientY - r.top) / r.height - 0.5
    el.style.setProperty('--rx', `${(-y * max).toFixed(2)}deg`)
    el.style.setProperty('--ry', `${(x * max).toFixed(2)}deg`)
    el.style.setProperty('--gx', `${((x + 0.5) * 100).toFixed(1)}%`)
    el.style.setProperty('--gy', `${((y + 0.5) * 100).toFixed(1)}%`)
    el.classList.add('tilting')
  }

  function leave() {
    const el = ref.current
    if (!el) return
    el.style.setProperty('--rx', '0deg')
    el.style.setProperty('--ry', '0deg')
    el.classList.remove('tilting')
  }

  return (
    <div className="tilt" ref={ref} onPointerMove={move} onPointerLeave={leave}>
      <div className="tilt-inner">{children}<span className="tilt-glare" aria-hidden="true" /></div>
    </div>
  )
}

// A check mark that draws itself in.
export function SuccessCheck({ size = 18 }: { size?: number }) {
  return (
    <svg className="success-check" width={size} height={size} viewBox="0 0 24 24" aria-hidden="true">
      <circle cx="12" cy="12" r="10" />
      <path d="M7.5 12.5l3 3 6-6.5" />
    </svg>
  )
}
