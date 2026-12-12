import { api } from '../lib/api'
import { useAuth } from '../lib/auth'
import { date, dateTime, label } from '../lib/format'
import { useLive } from '../lib/live'
import type { Role, User, UserStatus } from '../lib/types'
import { useAsync } from '../lib/useAsync'
import { ErrorBox } from '../components/Modal'
import { PageTitle } from '../components/PageTitle'

// Only reachable for ADMIN tokens; the backend enforces the same rule
// (403 for anyone else), this page just hides the link.
export function AdminPage() {
  const { user: me } = useAuth()
  const { notify } = useLive()
  const users = useAsync(() => api<User[]>('/api/admin/users'), [])
  const stats = useAsync(() => api<Record<string, number | boolean>>('/api/admin/ledger/stats'), [])

  async function update(u: User, change: { role?: Role; status?: UserStatus }) {
    try {
      await api(`/api/admin/users/${u.id}`, { method: 'PATCH', json: change })
      users.reload()
    } catch (e) {
      notify(e instanceof Error ? e.message : 'Update failed', 'error')
    }
  }

  async function remove(u: User) {
    if (!confirm(`Delete ${u.email}?`)) return
    try {
      await api(`/api/admin/users/${u.id}`, { method: 'DELETE' })
      users.reload()
    } catch (e) {
      notify(e instanceof Error ? e.message : 'Delete failed', 'error')
    }
  }

  return (
    <>
      <PageTitle title="Oversee" subtitle="users and the ledger">
        <button className="btn" onClick={async () => {
          try {
            const r = await api<unknown[]>('/api/admin/ledger/plaid/sync-all', { method: 'POST' })
            notify(`Synced ${r.length} bank connections`, 'success')
            stats.reload()
          } catch (e) { notify(e instanceof Error ? e.message : 'Sync failed', 'error') }
        }}>Sync all banks</button>
      </PageTitle>
      <ErrorBox error={users.error ?? stats.error} />
      {stats.data && (
        <div className="grid cols-3" style={{ marginBottom: 16 }}>
          {Object.entries(stats.data).map(([k, v]) => (
            <div className="card" key={k}>
              <div className="stat-label">{label(k.replace(/([A-Z])/g, '_$1'))}</div>
              <div className="stat-value">{typeof v === 'boolean' ? (v ? 'Yes' : 'No') : v}</div>
            </div>
          ))}
        </div>
      )}
      <p className="small muted">Admins manage logins and system health. They can't see anyone's balances or transactions.</p>
      <div className="card table-wrap">
        <table>
          <thead><tr><th>User</th><th>Role</th><th>Status</th><th>Joined</th><th>Last login</th><th /></tr></thead>
          <tbody>
            {(users.data ?? []).map((u) => {
              const self = u.id === me?.id
              return (
                <tr key={u.id}>
                  <td>{u.displayName}<div className="small muted">{u.email}</div></td>
                  <td>
                    <select value={u.role} disabled={self} onChange={(e) => update(u, { role: e.target.value as Role })} aria-label="Role">
                      <option value="NORMAL">User</option>
                      <option value="ADMIN">Admin</option>
                    </select>
                  </td>
                  <td>
                    <select value={u.status} disabled={self} onChange={(e) => update(u, { status: e.target.value as UserStatus })} aria-label="Status">
                      <option value="VERIFIED">Active</option>
                      <option value="UNVERIFIED">Unverified</option>
                      <option value="SUSPENDED">Suspended</option>
                    </select>
                  </td>
                  <td>{date(u.createdAt)}</td>
                  <td>{dateTime(u.lastLoginAt)}</td>
                  <td className="num">{!self && <button className="btn link danger" onClick={() => remove(u)}>Delete</button>}</td>
                </tr>
              )
            })}
          </tbody>
        </table>
      </div>
    </>
  )
}
