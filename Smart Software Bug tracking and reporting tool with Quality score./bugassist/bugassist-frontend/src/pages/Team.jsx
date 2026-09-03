import { useState, useEffect } from 'react'
import { usersApi } from '../api/users'
import { apiError } from '../api/client'
import { useAuth } from '../context/AuthContext'
import { useToast } from '../context/ToastContext'
import { Avatar, RoleTag, Spinner } from '../components/ui'

// Essential 2 (+ Extra): the team page. Admin/PM only. Manage each member's role/specialty,
// block/remove them, plus my Extra bits - approve pending sign-ups and hand out company IDs.
const SPECIALTIES = ['Frontend', 'Backend', 'Full-stack', 'QA / Testing']

// Essential 2: one person's card with the role/specialty/block/remove controls
function MemberCard({ m, canManage, roleOptions, onRemove, onBlockToggle, onRole, onSpecialty }) {
  return (
    <div className="card" style={{ display: 'flex', flexDirection: 'column', gap: 10, opacity: m.blocked ? 0.75 : 1 }}>
      <div style={{ display: 'flex', alignItems: 'center', gap: 12 }}>
        <Avatar user={m} size={42} />
        <div style={{ flex: 1, minWidth: 0 }}>
          <b style={{ fontSize: 14 }}>{m.name}</b>
          <div style={{ fontSize: 11.5, color: 'var(--faint)', overflow: 'hidden', textOverflow: 'ellipsis' }}>{m.email}</div>
          <div style={{ marginTop: 6, display: 'flex', alignItems: 'center', gap: 6, flexWrap: 'wrap' }}>
            <RoleTag role={m.role} />
            {m.blocked && (
              <span className="chip" style={{ fontSize: 11, background: 'var(--bad)', color: '#fff' }}>Blocked</span>
            )}
            {m.specialty
              ? <span className="chip" style={{ fontSize: 11 }}>{m.specialty}</span>
              : <span style={{ fontSize: 11, color: 'var(--faint)' }}>No specialty set</span>}
          </div>
        </div>
        <div style={{ textAlign: 'center' }}>
          <div style={{ fontSize: 20, fontWeight: 800, color: m.openCount ? 'var(--warn)' : 'var(--ok)' }}>{m.openCount}</div>
          <div style={{ fontSize: 10.5, color: 'var(--faint)' }}>open</div>
        </div>
      </div>

      {canManage && (
        <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap', alignItems: 'center', borderTop: '1px solid var(--line)', paddingTop: 10 }}>
          <select className="inp" style={{ padding: '4px 8px', fontSize: 12 }}
            value={roleOptions.includes(m.role) ? m.role : ''}
            onChange={(e) => onRole(m, e.target.value)}>
            {!roleOptions.includes(m.role) && <option value="">{m.role}</option>}
            {roleOptions.map((r) => <option key={r} value={r}>{r.charAt(0) + r.slice(1).toLowerCase().replace('_', ' ')}</option>)}
          </select>
          <select className="inp" style={{ padding: '4px 8px', fontSize: 12 }}
            value={SPECIALTIES.includes(m.specialty) ? m.specialty : ''}
            onChange={(e) => onSpecialty(m, e.target.value)}>
            <option value="">No specialty</option>
            {SPECIALTIES.map((s) => <option key={s} value={s}>{s}</option>)}
          </select>
          <div style={{ flex: 1 }} />
          <button className="btn sm" onClick={() => onBlockToggle(m)}>
            {m.blocked ? 'Unblock' : 'Block'}
          </button>
          <button className="btn sm" style={{ color: 'var(--bad)', borderColor: 'var(--bad)' }} onClick={() => onRemove(m)}>
            Remove
          </button>
        </div>
      )}
    </div>
  )
}

// Extra (pending approvals): a card for someone who registered and is waiting for an admin
// to give them a role + email a company id. Each one keeps its own role/specialty pick.
function PendingCard({ u, isAdmin, onApprove }) {
  const [role, setRole] = useState('DEVELOPER')
  const [specialty, setSpecialty] = useState('')
  const [busy, setBusy] = useState(false)

  const approve = async () => {
    setBusy(true)
    try { await onApprove(u, role, specialty) } finally { setBusy(false) }
  }

  return (
    <div className="card" style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
      <div style={{ display: 'flex', alignItems: 'center', gap: 12 }}>
        <Avatar user={u} size={42} />
        <div style={{ flex: 1, minWidth: 0 }}>
          <b style={{ fontSize: 14 }}>{u.name}</b>
          <div style={{ fontSize: 11.5, color: 'var(--faint)', overflow: 'hidden', textOverflow: 'ellipsis' }}>{u.email}</div>
          <div style={{ marginTop: 6 }}>
            <span className="chip" style={{ fontSize: 11, background: 'var(--warn)', color: '#fff' }}>Pending approval</span>
          </div>
        </div>
      </div>

      <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap', alignItems: 'center', borderTop: '1px solid var(--line)', paddingTop: 10 }}>
        <select className="inp" style={{ padding: '4px 8px', fontSize: 12 }} value={role} onChange={(e) => setRole(e.target.value)}>
          <option value="REPORTER">Reporter</option>
          <option value="DEVELOPER">Developer</option>
          <option value="PROJECT_MANAGER">Project Manager</option>
        </select>
        <select className="inp" style={{ padding: '4px 8px', fontSize: 12 }} value={specialty} onChange={(e) => setSpecialty(e.target.value)}>
          <option value="">No specialty</option>
          {SPECIALTIES.map((s) => <option key={s} value={s}>{s}</option>)}
        </select>
        <div style={{ flex: 1 }} />
        {isAdmin
          ? (
            <button className="btn sm pri" onClick={approve} disabled={busy}>
              {busy ? 'Sending…' : 'Approve & send ID'}
            </button>
          )
          : <span style={{ fontSize: 11.5, color: 'var(--faint)' }}>Only an admin can approve and send the company ID.</span>}
      </div>
    </div>
  )
}

export default function Team() {
  const { user } = useAuth()
  const { push } = useToast()
  const [team, setTeam] = useState(null)
  const [invites, setInvites] = useState([])
  const [pending, setPending] = useState([])
  const [role, setRole] = useState('DEVELOPER')
  const [specialty, setSpecialty] = useState('Frontend')
  const [creating, setCreating] = useState(false)

  const loadTeam = () => usersApi.team().then(setTeam).catch((e) => push(apiError(e), 'bad'))
  const loadInvites = () => usersApi.listInvites().then(setInvites).catch(() => {})
  const loadPending = () => usersApi.pending().then(setPending).catch(() => {})

  useEffect(() => {
    loadTeam()
    loadInvites()
    loadPending()
  }, [])

  if (team === null) return <Spinner />

  const projects = team.projects || []
  const unassigned = team.unassigned || []

  const isAdmin = user?.role === 'ADMIN'
  const isManager = isAdmin || user?.role === 'PROJECT_MANAGER'
  // Essential 2: a PM can't touch admin or other PM accounts - only an admin can
  const canManage = (m) =>
    isManager && m.id !== user?.id &&
    !(!isAdmin && (m.role === 'ADMIN' || m.role === 'PROJECT_MANAGER'))
  // same deal for the role dropdown - a non-admin never sees ADMIN/PROJECT_MANAGER in the list
  const roleOptions = isAdmin
    ? ['REPORTER', 'DEVELOPER', 'PROJECT_MANAGER', 'ADMIN']
    : ['REPORTER', 'DEVELOPER']

  const createId = async () => {
    setCreating(true)
    try {
      const c = await usersApi.createInvite(role, specialty)
      push(`Company ID created: ${c.code}`, 'ok')
      loadInvites()
    } catch (e) { push(apiError(e), 'bad') } finally { setCreating(false) }
  }

  const approvePending = async (u, chosenRole, chosenSpecialty) => {
    try {
      const result = await usersApi.approve(u.id, chosenRole, chosenSpecialty)
      push(`Approved — company ID ${result.code} emailed to ${u.name}`, 'ok')
      loadPending()
      loadInvites()
    } catch (e) { push(apiError(e), 'bad') }
  }

  const copy = (code) => {
    navigator.clipboard?.writeText(code)
    push(`Copied ${code}`, 'ok')
  }

  const removeMember = async (m) => {
    if (m.id === user?.id) return
    if (!window.confirm(`Remove ${m.name}? They will no longer be able to sign in.`)) return
    try {
      await usersApi.remove(m.id)
      push(`${m.name} removed`, 'ok')
      loadTeam()
    } catch (e) { push(apiError(e), 'bad') }
  }

  const blockToggle = async (m) => {
    try {
      if (m.blocked) { await usersApi.unblock(m.id); push(`${m.name} unblocked`, 'ok') }
      else { await usersApi.block(m.id); push(`${m.name} blocked`, 'ok') }
      loadTeam()
    } catch (e) { push(apiError(e), 'bad') }
  }

  const changeRole = async (m, value) => {
    if (!value || value === m.role) return
    try {
      await usersApi.setRole(m.id, value)
      push(`${m.name} is now ${value}`, 'ok')
      loadTeam()
    } catch (e) { push(apiError(e), 'bad') }
  }

  const changeSpecialty = async (m, value) => {
    try {
      await usersApi.setSpecialty(m.id, value)
      push(`Specialty updated for ${m.name}`, 'ok')
      loadTeam()
    } catch (e) { push(apiError(e), 'bad') }
  }

  const memberCard = (m) => (
    <MemberCard key={m.id} m={m} canManage={canManage(m)} roleOptions={roleOptions}
      onRemove={removeMember} onBlockToggle={blockToggle} onRole={changeRole} onSpecialty={changeSpecialty} />
  )

  return (
    <div style={{ display: 'grid', gap: 22 }}>
      {/* Extra: fresh sign-ups waiting for a role. A PM can see the list but only an admin approves. */}
      {pending.length > 0 && (
        <div>
          <div className="sec-label" style={{ marginBottom: 10 }}>
            Pending approvals <span style={{ color: 'var(--faint)', fontWeight: 500 }}>({pending.length})</span>
          </div>
          <div style={{ fontSize: 12.5, color: 'var(--faint)', marginBottom: 12 }}>
            These people registered and are waiting to be assigned a role. Approving one emails them a single-use company ID they use to finish signing up.
          </div>
          <div className="grid" style={{ gridTemplateColumns: 'repeat(auto-fill,minmax(320px,1fr))' }}>
            {pending.map((u) => (
              <PendingCard key={u.id} u={u} isAdmin={isAdmin} onApprove={approvePending} />
            ))}
          </div>
        </div>
      )}

      {/* Extra (company IDs): only admins/PMs ever reach this page thanks to the route guard */}
      <div className="card">
        <div className="sec-label">Create a company ID</div>
        <div style={{ fontSize: 12.5, color: 'var(--faint)', marginBottom: 12 }}>
          Generate a single-use company ID and share it with a new hire. When they sign up and enter it,
          they automatically join as a developer with the specialty you choose.
        </div>
        <div style={{ display: 'flex', gap: 10, flexWrap: 'wrap', alignItems: 'flex-end' }}>
          <div className="field" style={{ margin: 0 }}>
            <label>Role</label>
            <select className="inp" value={role} onChange={(e) => setRole(e.target.value)}>
              <option value="DEVELOPER">Developer</option>
            </select>
          </div>
          <div className="field" style={{ margin: 0 }}>
            <label>Specialty</label>
            <select className="inp" value={specialty} onChange={(e) => setSpecialty(e.target.value)}>
              <option value="Frontend">Frontend</option>
              <option value="Backend">Backend</option>
              <option value="Full-stack">Full-stack</option>
              <option value="QA / Testing">QA / Testing</option>
            </select>
          </div>
          <button className="btn pri" onClick={createId} disabled={creating}>
            {creating ? 'Creating…' : 'Generate ID'}
          </button>
        </div>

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
                  {c.specialty && <span className="chip" style={{ fontSize: 11 }}>{c.specialty}</span>}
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

      {/* one block per project, listing everyone on it whatever their role */}
      {projects.map((p) => (
        <div key={p.projectId}>
          <div className="sec-label" style={{ marginBottom: 10 }}>
            {p.projectKey} · {p.name}{' '}
            <span style={{ color: 'var(--faint)', fontWeight: 500 }}>({p.members.length})</span>
          </div>
          {p.members.length === 0
            ? <div style={{ fontSize: 12.5, color: 'var(--faint)' }}>No members yet.</div>
            : (
              <div className="grid" style={{ gridTemplateColumns: 'repeat(auto-fill,minmax(320px,1fr))' }}>
                {p.members.map(memberCard)}
              </div>
            )}
        </div>
      ))}

      {/* anyone not on a project yet ends up down here */}
      <div>
        <div className="sec-label" style={{ marginBottom: 10 }}>
          Unassigned <span style={{ color: 'var(--faint)', fontWeight: 500 }}>({unassigned.length})</span>
        </div>
        {unassigned.length === 0
          ? <div style={{ fontSize: 12.5, color: 'var(--faint)' }}>Everyone belongs to at least one project.</div>
          : (
            <div className="grid" style={{ gridTemplateColumns: 'repeat(auto-fill,minmax(320px,1fr))' }}>
              {unassigned.map(memberCard)}
            </div>
          )}
      </div>
    </div>
  )
}
