// Every JS-driven animation checks this; the CSS ones are switched off by the
// prefers-reduced-motion block in index.css.
export function prefersReducedMotion() {
  return typeof window !== 'undefined' && window.matchMedia('(prefers-reduced-motion: reduce)').matches
}
