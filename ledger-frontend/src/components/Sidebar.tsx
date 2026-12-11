import { useState } from 'react'
import { api } from '../lib/api'
import { useLive } from '../lib/live'
import type { Theme } from '../lib/theme'
import type { BudgetProgress, Connection, User } from '../lib/types'
import { useAsync } from '../lib/useAsync'
import { Icon, type IconName } from './Icons'

interface Leaf {
  path: string
  title: string
  icon: IconName
  badge?: { count: number; tone: 'mint' | 'peach'; label: string }
  quickAdd?: { href: string; label: string }
  adminOnly?: boolean
}

interface Group {
  title: string
  icon: IconName
  children: Leaf[]
}

type Item = Leaf | Group

const isGroup = (item: Item): item is Group => 'children' in item

export function Sidebar({ active, user, collapsed, onToggleCollapsed, theme, onToggleTheme, onLogout }: {
  active: string
  user: User
  collapsed: boolean
  onToggleCollapsed: () => void
  theme: Theme
  onToggleTheme: () => void
  onLogout: () => void
}) {
  const { version, connected } = useLive()
  const budgets = useAsync(() => api<BudgetProgress[]>('/api/budgets'), [version])
  const connections = useAsync(() => api<Connection[]>('/api/connections'), [version])
  const [openGroups, setOpenGroups] = useState<Record<string, boolean>>({})

  const isAdmin = user.role === 'ADMIN'
  const atRisk = (budgets.data ?? []).filter((b) => b.status !== 'OK').length
  const banks = (connections.data ?? []).length

  const items: Item[] = [
    { path: 'dashboard', title: 'Dashboard', icon: 'home' },
    {
      title: 'Money', icon: 'wallet', children: [
        { path: 'accounts', title: 'Accounts', icon: 'card' },
        { path: 'transactions', title: 'Transactions', icon: 'list', quickAdd: { href: '#/transactions?new=1', label: 'Add transaction' } },
        { path: 'banks', title: 'Linked banks', icon: 'bank', badge: { count: banks, tone: 'mint', label: `${banks} linked` } },
      ],
    },
    { path: 'budgets', title: 'Budgets', icon: 'pie', badge: { count: atRisk, tone: 'peach', label: `${atRisk} near or over limit` } },
    { path: 'settings', title: 'Settings', icon: 'gear' },
    { path: 'admin', title: 'Admin', icon: 'shield', adminOnly: true },
  ]
  const visible = (leaf: Leaf) => !leaf.adminOnly || isAdmin

  const leafLink = (leaf: Leaf, child = false) => (
    <div key={leaf.path} className={`nav-row${child ? ' child' : ''}${active === leaf.path ? ' active' : ''}`}>
      <a href={`#/${leaf.path}`} className="nav-link" aria-current={active === leaf.path ? 'page' : undefined}
        title={collapsed ? leaf.title : undefined}>
        <span className="nav-icon">
          <Icon name={leaf.icon} />
          {collapsed && leaf.badge && leaf.badge.count > 0 && <i className={`dot ${leaf.badge.tone}`} />}
        </span>
        <span className="nav-text">{leaf.title}</span>
      </a>
      {!collapsed && leaf.quickAdd && (
        <a href={leaf.quickAdd.href} className="nav-add" aria-label={leaf.quickAdd.label} title={leaf.quickAdd.label}>
          <Icon name="plus" size={14} />
        </a>
      )}
      {!collapsed && leaf.badge && leaf.badge.count > 0 && (
        <span className={`nav-badge ${leaf.badge.tone}`} title={leaf.badge.label}>{leaf.badge.count}</span>
      )}
      {!collapsed && child && active === leaf.path && <span className="nav-chevron"><Icon name="chevronRight" size={16} /></span>}
    </div>
  )

  return (
    <nav className={`sidebar${collapsed ? ' collapsed' : ''}`} aria-label="Main">
      <div className="sidebar-top">
        <a href="#/dashboard" className="logo" aria-label="Ledger home"><span /></a>
        {!collapsed && <span className="logo-name">Ledger</span>}
      </div>
      <button className="collapse-btn" onClick={onToggleCollapsed}
        aria-label={collapsed ? 'Expand sidebar' : 'Collapse sidebar'} title={collapsed ? 'Expand' : 'Collapse'}>
        <Icon name={collapsed ? 'chevronRight' : 'chevronLeft'} size={16} />
      </button>

      <div className="nav">
        {items.map((item) => {
          if (!isGroup(item)) return visible(item) ? leafLink(item) : null
          const children = item.children.filter(visible)
          // The narrow rail has no room for nesting, so groups flatten to their pages.
          if (collapsed) return children.map((c) => leafLink(c))
          const containsActive = children.some((c) => c.path === active)
          const open = openGroups[item.title] ?? containsActive
          return (
            <div key={item.title}>
              <div className={`nav-row${containsActive && !open ? ' active' : ''}${open ? ' open' : ''}`}>
                <button className="nav-link" aria-expanded={open}
                  onClick={() => setOpenGroups((g) => ({ ...g, [item.title]: !open }))}>
                  <span className="nav-icon"><Icon name={item.icon} /></span>
                  <span className="nav-text">{item.title}</span>
                  <span className={`nav-caret${open ? ' up' : ''}`}><Icon name="chevronDown" size={16} /></span>
                </button>
              </div>
              {open && <div className="nav-children">{children.map((c) => leafLink(c, true))}</div>}
            </div>
          )
        })}
      </div>

      <div className="sidebar-footer">
        <button className="nav-link footer-btn" onClick={onToggleTheme} title={collapsed ? 'Toggle theme' : undefined}
          aria-label={`Switch to ${theme === 'dark' ? 'light' : 'dark'} mode`}>
          <span className="nav-icon"><Icon name={theme === 'dark' ? 'sun' : 'moon'} /></span>
          <span className="nav-text">{theme === 'dark' ? 'Light mode' : 'Dark mode'}</span>
        </button>
        <div className="user-chip" title={collapsed ? `${user.displayName} · ${connected ? 'Live' : 'Offline'}` : undefined}>
          <span className="avatar">
            {user.displayName.slice(0, 1).toUpperCase()}
            <i className={`live-dot${connected ? ' on' : ''}`} />
          </span>
          <span className="nav-text user-meta">
            <strong>{user.displayName}</strong>
            <span>{isAdmin ? 'Admin · ' : ''}{connected ? 'Live' : 'Offline'}</span>
          </span>
        </div>
        <button className="nav-link footer-btn" onClick={onLogout} title={collapsed ? 'Log out' : undefined}>
          <span className="nav-icon"><Icon name="logout" /></span>
          <span className="nav-text">Log out</span>
        </button>
      </div>
    </nav>
  )
}
