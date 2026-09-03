import { useState, useEffect } from 'react'
import { useNavigate } from 'react-router-dom'
import { projectsApi } from '../api/projects'
import { usersApi } from '../api/users'
import { membershipsApi } from '../api/memberships'
import { apiError } from '../api/client'
import { useToast } from '../context/ToastContext'
import { useAuth } from '../context/AuthContext'
import { Modal } from '../components/Modal'
import { Icon, Spinner, RoleTag, fmtDate } from '../components/ui'

// Essential 3/4: the projects page - cards for each project, create-project modal, and
// (managers) a manage-members modal. Clicking a card jumps to that project's bugs.
export default function Projects() {
  const { push } = useToast()
  const { user } = useAuth()
  // admins AND project managers can manage a project's members
  const isManager = user?.role === 'ADMIN' || user?.role === 'PROJECT_MANAGER'
  const navigate = useNavigate()
  const [projects, setProjects] = useState(null)
  const [show, setShow] = useState(false)
  const [name, setName] = useState('')
  const [key, setKey] = useState('')
  const [desc, setDesc] = useState('')
  const [busy, setBusy] = useState(false)
  const [manage, setManage] = useState(null)   // project currently open in the admin members modal

  const load = () => projectsApi.list().then(setProjects).catch((e) => push(apiError(e), 'bad'))
  useEffect(() => { load() }, [])

  const create = async () => {
    if (!name.trim() || !key.trim()) { push('Project needs a name and a short key', 'bad'); return }
    setBusy(true)
    try {
      await projectsApi.create(key.trim().toUpperCase().slice(0, 6), name.trim(), desc.trim())
      push('Project created', 'ok')
      setShow(false); setName(''); setKey(''); setDesc('')
      load()
    } catch (e) { push(apiError(e), 'bad') }
    finally { setBusy(false) }
  }

  if (projects === null) return <Spinner />

  return (
    <div>
      <div style={{ display: 'flex', justifyContent: 'flex-end', marginBottom: 14 }}>
        <button className="btn pri" onClick={() => setShow(true)}><Icon name="plus" size={15} />New project</button>
      </div>
      <div className="grid" style={{ gridTemplateColumns: 'repeat(auto-fill,minmax(280px,1fr))' }}>
        {projects.map((p) => (
          <div className="card" key={p.id} onClick={() => navigate('/bugs?project=' + p.id)}
            style={{ cursor: 'pointer' }} title={'View bugs in ' + p.projectKey}>
            <div style={{ display: 'flex', alignItems: 'center', gap: 10, marginBottom: 8 }}>
              <span className="chip" style={{ fontWeight: 700, color: 'var(--accent)' }}>{p.projectKey}</span>
              <b style={{ fontSize: 15 }}>{p.name}</b>
            </div>
            <p style={{ fontSize: 12.5, color: 'var(--muted)', margin: '0 0 12px' }}>{p.description || 'No description.'}</p>
            <div style={{ display: 'flex', gap: 16, fontSize: 12, alignItems: 'center' }}>
              <span><b style={{ fontSize: 16 }}>{p.bugCount}</b> <span style={{ color: 'var(--faint)' }}>bugs</span></span>
              <span><b style={{ fontSize: 16, color: 'var(--warn)' }}>{p.openCount}</b> <span style={{ color: 'var(--faint)' }}>open</span></span>
              <span style={{ marginLeft: 'auto', fontSize: 11.5, color: 'var(--accent)', fontWeight: 600 }}>View bugs →</span>
            </div>
            <div style={{ display: 'flex', alignItems: 'center', gap: 6, marginTop: 10, fontSize: 11.5, color: 'var(--faint)' }}>
              <Icon name="users" size={13} />
              <span>
                {(p.members?.length || 0)} member{(p.members?.length || 0) === 1 ? '' : 's'}
                {p.members?.length > 0 && (
                  <span style={{ color: 'var(--muted)' }}>{' · ' + p.members.map((m) => m.name).join(', ')}</span>
                )}
              </span>
            </div>
            {isManager && (
              <button className="btn ghost sm" style={{ marginTop: 12, width: '100%', justifyContent: 'center' }}
                onClick={(e) => { e.stopPropagation(); setManage(p) }}>
                <Icon name="users" size={14} />Manage members
              </button>
            )}
          </div>
        ))}
      </div>

      {isManager && manage && (
        <MembersModal project={manage} onClose={() => setManage(null)} push={push} />
      )}

      {show && (
        <Modal title="Create project" icon="folder" onClose={() => setShow(false)}
          foot={<>
            <button className="btn ghost" onClick={() => setShow(false)}>Cancel</button>
            <button className="btn pri" onClick={create} disabled={busy}>{busy ? 'Creating…' : 'Create'}</button>
          </>}>
          <div className="field">
            <label>Project name <span className="req">*</span></label>
            <input className="inp" value={name} onChange={(e) => setName(e.target.value)} placeholder="e.g. ShopFlow E-Commerce" />
          </div>
          <div className="field">
            <label>Short key <span className="req">*</span></label>
            <input className="inp mono" value={key} onChange={(e) => setKey(e.target.value.toUpperCase())} placeholder="SHOP" maxLength={6} />
            <div className="hint">Used in bug IDs, e.g. SHOP-042.</div>
          </div>
          <div className="field">
            <label>Description</label>
            <textarea className="ta" value={desc} onChange={(e) => setDesc(e.target.value)} placeholder="What is this project?" />
          </div>
        </Modal>
      )}
    </div>
  )
}

// Essential 2/3/4 (+ Extra): manager modal (admin or project manager) to add/remove people on
// a project. Changes don't apply straight away - they go out as requests the user confirms in their bell.
function MembersModal({ project, onClose, push }) {
  const [data, setData] = useState(null)          // holds both members and pending requests
  const [users, setUsers] = useState([])
  const [userId, setUserId] = useState('')
  const [action, setAction] = useState('ADD')
  const [busy, setBusy] = useState(false)

  const load = () =>
    membershipsApi.projectMembership(project.id).then(setData).catch((e) => push(apiError(e), 'bad'))

  useEffect(() => {
    load()
    usersApi.all().then((all) => setUsers(all.filter((u) => u.role !== 'ADMIN'))).catch(() => {})
  }, [])

  const submit = async () => {
    if (!userId) { push('Pick a user first', 'bad'); return }
    setBusy(true)
    try {
      await membershipsApi.requestChange(project.id, userId, action)
      push('Request sent — pending the user’s confirmation', 'ok')
      setUserId('')
      load()
    } catch (e) { push(apiError(e), 'bad') }
    finally { setBusy(false) }
  }

  const pending = (data?.requests || []).filter((r) => r.status === 'PENDING')

  return (
    <Modal title={'Members · ' + project.name} icon="users" onClose={onClose}
      foot={<button className="btn ghost" onClick={onClose}>Close</button>}>
      <div className="field">
        <label>Add or remove a user</label>
        <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
          <select className="sel" style={{ flex: 1, minWidth: 160 }} value={userId} onChange={(e) => setUserId(e.target.value)}>
            <option value="">Select a user…</option>
            {users.map((u) => (
              <option key={u.id} value={u.id}>{u.name} ({u.role})</option>
            ))}
          </select>
          <select className="sel" style={{ width: 120 }} value={action} onChange={(e) => setAction(e.target.value)}>
            <option value="ADD">Add</option>
            <option value="REMOVE">Remove</option>
          </select>
          <button className="btn pri" onClick={submit} disabled={busy}>{busy ? 'Sending…' : 'Request'}</button>
        </div>
        <div className="hint">The change only takes effect after the user confirms it in their notifications.</div>
      </div>

      {data === null ? <Spinner /> : (
        <>
          <div className="divider" />
          <div style={{ fontWeight: 700, fontSize: 13, marginBottom: 8 }}>Current members ({data.members.length})</div>
          {data.members.length === 0 && <div style={{ fontSize: 12.5, color: 'var(--faint)' }}>No confirmed members yet.</div>}
          {data.members.map((m) => (
            <div key={m.id} style={{ display: 'flex', alignItems: 'center', gap: 8, padding: '5px 0', fontSize: 13 }}>
              <b>{m.name}</b><RoleTag role={m.role} />
              <span style={{ color: 'var(--faint)', fontSize: 12 }}>{m.email}</span>
            </div>
          ))}

          <div className="divider" />
          <div style={{ fontWeight: 700, fontSize: 13, marginBottom: 8 }}>Pending confirmations ({pending.length})</div>
          {pending.length === 0 && <div style={{ fontSize: 12.5, color: 'var(--faint)' }}>No pending requests.</div>}
          {pending.map((r) => (
            <div key={r.id} className="reason" style={{ marginTop: 8 }}>
              <b>{r.targetUserName}</b> — {r.action === 'ADD' ? 'to be ADDED' : 'to be REMOVED'} · requested by {r.initiatedByName} · {fmtDate(r.createdAt)}
              <span className="pill" style={{ marginLeft: 8 }}>Pending user confirmation</span>
            </div>
          ))}
        </>
      )}
    </Modal>
  )
}
