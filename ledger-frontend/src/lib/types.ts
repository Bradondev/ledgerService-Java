// Shapes returned by user-service and ledger-service.

export type Role = 'NORMAL' | 'ADMIN'
export type UserStatus = 'UNVERIFIED' | 'VERIFIED' | 'SUSPENDED'

export interface User {
  id: string
  email: string
  displayName: string
  role: Role
  status: UserStatus
  baseCurrency: string
  createdAt: string
  lastLoginAt: string | null
}

export interface AuthResponse {
  token: string
  tokenType: string
  expiresAt: string
  user: User
}

export type AccountType = 'ASSET' | 'LIABILITY' | 'EQUITY' | 'REVENUE' | 'EXPENSE'
export type AccountSubtype =
  | 'CHECKING' | 'SAVINGS' | 'CASH' | 'INVESTMENT' | 'RETIREMENT' | 'CRYPTO'
  | 'CREDIT_CARD' | 'LOAN' | 'MORTGAGE' | 'OTHER'

export const SUBTYPES: AccountSubtype[] = [
  'CHECKING', 'SAVINGS', 'CASH', 'INVESTMENT', 'RETIREMENT', 'CRYPTO', 'CREDIT_CARD', 'LOAN', 'MORTGAGE', 'OTHER',
]
export const LIABILITY_SUBTYPES: AccountSubtype[] = ['CREDIT_CARD', 'LOAN', 'MORTGAGE']

export interface Account {
  id: string
  name: string
  accountType: AccountType
  subtype: AccountSubtype
  currency: string
  institution: string | null
  mask: string | null
  source: 'MANUAL' | 'PLAID' | 'SYSTEM'
  connectionId: string | null
  archived: boolean
  balance: number
  createdAt: string
}

export type TransactionType = 'TRANSFER' | 'INCOME' | 'EXPENSE' | 'ADJUSTMENT' | 'REVERSAL'

export interface Transaction {
  id: string
  type: TransactionType
  status: 'PENDING' | 'POSTED' | 'REVERSED'
  source: 'MANUAL' | 'PLAID' | 'SYSTEM'
  amount: number
  currency: string
  fromAccountId: string | null
  toAccountId: string | null
  description: string | null
  merchantName: string | null
  category: string | null
  occurredAt: string
  createdAt: string
}

export interface Page<T> {
  content: T[]
  page: number
  size: number
  totalElements: number
  totalPages: number
}

export interface BudgetProgress {
  id: string
  category: string
  monthlyLimit: number
  currency: string
  month: string
  spent: number
  remaining: number
  percentUsed: number
  status: 'OK' | 'WARNING' | 'OVER'
}

export interface Summary {
  baseCurrency: string
  netWorth: number
  totalAssets: number
  totalLiabilities: number
  accounts: {
    id: string; name: string; accountType: AccountType; subtype: AccountSubtype
    institution: string | null; currency: string; balance: number; convertedBalance: number | null
  }[]
  institutions: { institution: string; total: number; accountCount: number }[]
  month: string
  monthIncome: number
  monthExpenses: number
  monthSpendingByCategory: { category: string; amount: number }[]
  cashflow: { month: string; income: number; expenses: number; net: number }[]
  fxRateDate: string | null
  unconvertedCurrencies: string[]
  generatedAt: string
}

export interface NetWorthPoint {
  asOf: string
  netWorth: number
  assets: number
  liabilities: number
}

export interface Connection {
  id: string
  institutionName: string | null
  status: 'ACTIVE' | 'ERROR'
  lastError: string | null
  lastSyncedAt: string | null
  accountCount: number
  createdAt: string
}

export interface SyncResult {
  connectionId: string
  institutionName: string | null
  accountsSynced: number
  transactionsAdded: number
  transactionsModified: number
  transactionsRemoved: number
  balanceAdjustments: number
  syncedAt: string
}

export interface Insights {
  configured: boolean
  model: string
  month: string | null
  headline: string | null
  insights: string[]
  generatedAt: string | null
}
