import type { CSSProperties } from 'react'
import { label } from '../lib/format'
import { isLiability } from '../lib/accounts'
import type { Account, AccountSubtype } from '../lib/types'

// Physical-card palette: the same in light and dark mode, always with dark ink.
const THEMES = [
  { bg: '#e9e4da', art: '#e8542f' },
  { bg: '#d4f564', art: '#a3d12c' },
  { bg: '#a9d8f8', art: '#4ea7e8' },
  { bg: '#c3bff9', art: '#7f78f0' },
  { bg: '#aef0d9', art: '#3fc79a' },
  { bg: '#fbcfb2', art: '#f08a4b' },
  { bg: '#f3b0dc', art: '#e062b8' },
  { bg: '#f9a3a3', art: '#e4504f' },
]

// Stable per position in the user's full account list, so a card keeps its color on the detail page.
function cardTheme(index: number) {
  return THEMES[((index % THEMES.length) + THEMES.length) % THEMES.length]
}

// "$", "72,738", ".20" so the whole number can be set large like a printed card.
function balanceParts(value: number, currency: string) {
  try {
    const parts = new Intl.NumberFormat(undefined, { style: 'currency', currency }).formatToParts(value)
    const pick = (...types: string[]) => parts.filter((p) => types.includes(p.type)).map((p) => p.value).join('')
    return { symbol: pick('currency'), whole: pick('minusSign', 'integer', 'group'), cents: pick('decimal', 'fraction') }
  } catch {
    return { symbol: '', whole: value.toFixed(0), cents: ` ${currency}` }
  }
}

export function AccountCard({ account, index }: { account: Account; index: number }) {
  const theme = cardTheme(index)
  const owed = isLiability(account)
  // Debts read as "owed $2,997", not "owed $-2,997".
  const b = balanceParts(owed ? Math.abs(account.balance) : account.balance, account.currency)
  return (
    <div className="acct-card" style={{ '--card-bg': theme.bg, '--card-art': theme.art } as CSSProperties}>
      <CardArt subtype={account.subtype} />
      <div className="acct-card-top">
        <span className="acct-card-name">{account.name}</span>
        <span className="acct-card-inst">{account.institution ?? (account.source === 'PLAID' ? 'Linked' : 'Manual')}</span>
      </div>
      <div className="acct-card-bottom">
        <span className="acct-card-balance">
          {owed && <span className="acct-card-owed">owed</span>}
          <span className="sym">{b.symbol}</span>{b.whole}<span className="cents">{b.cents}</span>
        </span>
        <span className="acct-card-mask">{account.mask ? `•••• ${account.mask}` : label(account.subtype)}</span>
      </div>
    </div>
  )
}

// Bold geometric art per account kind, drawn over the card colour (after the reference).
function CardArt({ subtype }: { subtype: AccountSubtype }) {
  const shapes: Record<string, React.ReactNode> = {
    CREDIT_CARD: <>
      <path d="M20 40 A60 60 0 0 1 20 160 Z" />
      <path d="M100 40 A60 60 0 0 1 100 160 Z" />
      <circle cx="235" cy="100" r="62" />
    </>,
    CHECKING: <>
      <circle cx="120" cy="100" r="70" />
      <circle cx="225" cy="100" r="70" opacity={0.65} />
    </>,
    SAVINGS: <>
      <path d="M40 200 A120 120 0 0 1 280 200 Z" />
      <path d="M90 200 A70 70 0 0 1 230 200 Z" opacity={0.55} />
    </>,
    INVESTMENT: <>
      <rect x="70" y="120" width="44" height="80" rx="22" />
      <rect x="135" y="80" width="44" height="120" rx="22" />
      <rect x="200" y="35" width="44" height="165" rx="22" />
    </>,
    CRYPTO: <>
      <path d="M160 20 L240 100 L160 180 L80 100 Z" />
      <path d="M250 40 L290 80 L250 120 L210 80 Z" opacity={0.6} />
    </>,
    CASH: <>
      {[0, 1, 2].flatMap((r) => [0, 1, 2, 3].map((c) => <circle key={`${r}${c}`} cx={95 + c * 52} cy={52 + r * 48} r="20" />))}
    </>,
    LOAN: <>
      <path d="M0 200 L200 0 L280 0 L80 200 Z" />
      <path d="M140 200 L320 20 L320 100 L220 200 Z" opacity={0.6} />
    </>,
    MORTGAGE: <>
      <path d="M90 110 L170 40 L250 110 Z" />
      <rect x="110" y="110" width="120" height="90" />
    </>,
  }
  const art = shapes[subtype] ?? shapes[subtype === 'RETIREMENT' ? 'INVESTMENT' : ''] ?? <circle cx="200" cy="100" r="80" />
  return (
    <svg className="acct-card-art" viewBox="0 0 320 200" preserveAspectRatio="xMidYMid slice" aria-hidden="true">
      <g fill="var(--card-art)">{art}</g>
    </svg>
  )
}
