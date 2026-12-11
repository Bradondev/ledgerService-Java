import { LIABILITY_SUBTYPES, type Account } from './types'

// Liabilities (cards, loans) show what's owed rather than what's held.
export function isLiability(account: Account) {
  return account.accountType === 'LIABILITY' || LIABILITY_SUBTYPES.includes(account.subtype)
}
