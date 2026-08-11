import { useState, useEffect } from 'react'
import { usersApi } from '../api/users'
import { bugsApi } from '../api/bugs'
import { apiError } from '../api/client'
import { useAuth } from '../context/AuthContext'
import { useToast } from '../context/ToastContext'
import { Avatar, RoleTag, Spinner } from '../components/ui'

const ROLES = ['REPORTER', 'DEVELOPER', 'ADMIN']

export default function Team() {
  const { user } = useAuth()
  const { push } = useToast()
  const [users, setUsers] = useState(null)
  const [bugs, setBugs] = useState([])
  const [savingId, setSavingId] = useState(null)
  const [invites, setInvites] = useState([])
  const [creating, setCreating] = useState(false)

  const isAdmin = user?.role === 'ADMIN'

  const loadInvites = () => usersApi.listInvites().then(setInvites).catch(() => {})

  useEffect(() => {
    usersApi.all().then(setUsers).catch((e) => push(apiError(e), 'bad'))
    bugsApi.list().then(setBugs).catch(() => {})
    if (isAdmin) loadInvites()
  }, [])

  if (users === null) return <Spinner />

  const createId = async () => {
    setCreating(true)
    try {
      const c = await usersApi.createInvite()
      push(`Company ID created: ${c.code}`, 'ok')
      loadInvites()
    } catch (e) { push(apiError(e), 'bad') } finally { setCreating(false) }
  }

  const copy = (code) => {
    navigator.clipboard?.writeText(code)
    push(`Copied ${code}`, 'ok')
  }

  const open = (id) => bugs.filter((b) => b.assignee?.id === id && !['RESOLVED', 'CLOSED', 'DUPLICATE'].includes(b.status)).length
  const resolved = (id) => bugs.filter((b) => b.assignee?.id === id && ['RESOLVED', 'CLOSED'].includes(b.status)).length

  const changeRole = async (id, role) => {
    setSavingId(id)
    try {
      const updated = await usersApi.setRole(id, role)
      setUsers((cur) => cur.map((u) => (u.id === id ? { ...u, role: updated.role } : u)))
      push(`${updated.name} is now ${role.toLowerCase()}.`, 'ok')
    } catch (e) { push(apiError(e), 'bad') } finally { setSavingId(null) }
  }

  return (
    <div>
      <div style={{ fontSize: 12.5, color: 'var(--faint)', marginBottom: 14 }}>
        {isAdmin
          ? 'As an admin you can assign each member’s role below. New sign-ups start as reporters.'
          : 'Team members and their roles. Only an admin can change roles.'}
      </div>

      {isAdmin && (
        <div className="card" style={{ marginBottom: 18 }}>
          <div className="sec-label">Company IDs</div>
          <div style={{ fontSize: 12.5, color: 'var(--faint)', marginBottom: 12 }}>
            Generate a single-use company ID and share it with a new hire. When they sign up and enter it
            during email verification, they automatically join as a <b>developer</b>.
          </div>
          <button className="btn pri" onClick={createId} disabled={creating}>
            {creating ? 'Creating…' : 'Generate developer ID'}
          </button>

          {invites.length > 0 && (
            <div style={{ marginTop: 16 }}>
              <div className="sec-label">Issued IDs</div>
              <div style={{ display: 'grid', gap: 6 }}>
                {invites.map((c) => (
                  <div key={c.id} style={{
                    display: 'flex', alignItems: 'center', gap: 10, fontSize: 12.5,
                    padding: '7px 10px', border: '1px solid var(--line)', borderRadius: 8,
                    opacity: c.used ? 0.55 : 1,
                  }}>
                    <b className="mono" style={{ fontSize: 13, letterSpacing: 1 }}>{c.code}</b>
                    <RoleTag role={c.role} />
                    <div style={{ flex: 1 }} />
                    {c.used
                      ? <span style={{ color: 'var(--faint)' }}>Used by {c.usedByEmail}</span>
                      : <button className="btn" onClick={() => copy(c.code)} style={{ fontSize: 11.5, padding: '3px 9px' }}>Copy</button>}
                  </div>
                ))}
              </div>
            </div>
          )}
        </div>
      )}

      <div className="grid" style={{ gridTemplateColumns: 'repeat(auto-fill,minmax(300px,1fr))' }}>
        {users.map((d) => (
          <div className="card" key={d.id}>
            <div style={{ display: 'flex', alignItems: 'center', gap: 12, marginBottom: 12 }}>
              <Avatar user={d} size={44} />
              <div style={{ minWidth: 0 }}>
                <b style={{ fontSize: 15 }}>{d.name}</b>
                <div style={{ fontSize: 12, color: 'var(--faint)', overflow: 'hidden', textOverflow: 'ellipsis' }}>{d.email}</div>
              </div>
            </div>

            <div className="sec-label">Role</div>
            {isAdmin ? (
              <select className="inp" value={d.role} disabled={savingId === d.id}
                onChange={(e) => changeRole(d.id, e.target.value)}
                style={{ marginBottom: 12 }}>
                {ROLES.map((r) => <option key={r} value={r}>{r.charAt(0) + r.slice(1).toLowerCase()}</option>)}
              </select>
            ) : (
              <div style={{ marginBottom: 12 }}><span className="chip" style={{ fontSize: 11 }}>{d.role}</span></div>
            )}

            <div className="sec-label">Skills</div>
            <div style={{ display: 'flex', flexWrap: 'wrap', gap: 6, marginBottom: 14 }}>
              {(d.skills || []).length === 0 ? <span style={{ fontSize: 12, color: 'var(--faint)' }}>No skills listed</span> :
                [...new Set(d.skills)].map((s) => <span className="chip" key={s} style={{ fontSize: 11 }}>{s}</span>)}
            </div>
            <div style={{ display: 'flex', gap: 16 }}>
              <div><div style={{ fontSize: 22, fontWeight: 800, color: 'var(--warn)' }}>{open(d.id)}</div><div style={{ fontSize: 11, color: 'var(--faint)' }}>open</div></div>
              <div><div style={{ fontSize: 22, fontWeight: 800, color: 'var(--ok)' }}>{resolved(d.id)}</div><div style={{ fontSize: 11, color: 'var(--faint)' }}>resolved</div></div>
            </div>
          </div>
        ))}
      </div>
    </div>
  )
}
