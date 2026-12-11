export function money(value: number | null | undefined, currency = 'USD') {
  if (value === null || value === undefined) return '—'
  try {
    return new Intl.NumberFormat(undefined, { style: 'currency', currency }).format(value)
  } catch {
    return `${value.toFixed(2)} ${currency}`
  }
}

export function compactMoney(value: number, currency = 'USD') {
  try {
    return new Intl.NumberFormat(undefined, { style: 'currency', currency, notation: 'compact', maximumFractionDigits: 1 }).format(value)
  } catch {
    return value.toFixed(0)
  }
}

export function date(iso: string | null | undefined) {
  if (!iso) return '—'
  return new Date(iso).toLocaleDateString(undefined, { year: 'numeric', month: 'short', day: 'numeric' })
}

export function dateTime(iso: string | null | undefined) {
  if (!iso) return '—'
  return new Date(iso).toLocaleString(undefined, { dateStyle: 'medium', timeStyle: 'short' })
}

export function monthLabel(yyyyMm: string) {
  const [y, m] = yyyyMm.split('-').map(Number)
  return new Date(Date.UTC(y, m - 1, 15)).toLocaleDateString(undefined, { month: 'short', timeZone: 'UTC' })
}

// FOOD_AND_DRINK -> Food and drink
export function label(constant: string | null | undefined) {
  if (!constant) return '—'
  const s = constant.toLowerCase().replace(/_/g, ' ')
  return s.charAt(0).toUpperCase() + s.slice(1)
}

export function newIdempotencyKey() {
  return crypto.randomUUID()
}
