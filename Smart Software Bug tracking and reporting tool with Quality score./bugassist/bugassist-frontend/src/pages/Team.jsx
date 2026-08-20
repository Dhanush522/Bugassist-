import { useState, useEffect } from 'react'
import { usersApi } from '../api/users'
import { apiError } from '../api/client'
import { useToast } from '../context/ToastContext'
import { Avatar, RoleTag, Spinner } from '../components/ui'

function MemberCard({ m }) {
  return (
    <div className="card" style={{ display: 'flex', alignItems: 'center', gap: 12 }}>
      <Avatar user={m} size={42} />
      <div style={{ flex: 1, minWidth: 0 }}>
        <b style={{ fontSize: 14 }}>{m.name}</b>
        <div style={{ fontSize: 11.5, color: 'var(--faint)', overflow: 'hidden', textOverflow: 'ellipsis' }}>{m.email}</div>
        <div style={{ marginTop: 6, display: 'flex', alignItems: 'center', gap: 6, flexWrap: 'wrap' }}>
          <RoleTag role={m.role} />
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
  )
}

export default function Team() {
  const { push } = useToast()
  const [team, setTeam] = useState(null)
  const [invites, setInvites] = useState([])
  const [role, setRole] = useState('DEVELOPER')
  const [specialty, setSpecialty] = useState('Frontend')
  const [creating, setCreating] = useState(false)

  const loadInvites = () => usersApi.listInvites().then(setInvites).catch(() => {})

  useEffect(() => {
    usersApi.team().then(setTeam).catch((e) => push(apiError(e), 'bad'))
    loadInvites()
  }, [])

  if (team === null) return <Spinner />

  // Group members by project; a member with no open bugs is "Free".
  const byProject = {}
  const free = []
  for (const m of team) {
    if (!m.projects || m.projects.length === 0) { free.push(m); continue }
    for (const p of m.projects) (byProject[p] ||= []).push(m)
  }
  const projectKeys = Object.keys(byProject).sort()

  const createId = async () => {
    setCreating(true)
    try {
      const c = await usersApi.createInvite(role, specialty)
      push(`Company ID created: ${c.code}`, 'ok')
      loadInvites()
    } catch (e) { push(apiError(e), 'bad') } finally { setCreating(false) }
  }

  const copy = (code) => {
    navigator.clipboard?.writeText(code)
    push(`Copied ${code}`, 'ok')
  }

  return (
    <div style={{ display: 'grid', gap: 22 }}>
      {/* Admin: create company IDs */}
      <div className="card">
        <div className="sec-label">Create a company ID</div>
        <div style={{ fontSize: 12.5, color: 'var(--faint)', marginBottom: 12 }}>
          Generate a single-use company ID and share it with a new hire. When they sign up and enter it,
          they automatically join as a developer or tester with the specialty you choose.
        </div>
        <div style={{ display: 'flex', gap: 10, flexWrap: 'wrap', alignItems: 'flex-end' }}>
          <div className="field" style={{ margin: 0 }}>
            <label>Role</label>
            <select className="inp" value={role} onChange={(e) => setRole(e.target.value)}>
              <option value="DEVELOPER">Developer</option>
              <option value="TESTER">Tester</option>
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

      {/* By project */}
      {projectKeys.map((p) => (
        <div key={p}>
          <div className="sec-label" style={{ marginBottom: 10 }}>{p} team</div>
          <div className="grid" style={{ gridTemplateColumns: 'repeat(auto-fill,minmax(300px,1fr))' }}>
            {byProject[p].map((m) => <MemberCard key={m.id + p} m={m} />)}
          </div>
        </div>
      ))}

      {/* Free / available */}
      <div>
        <div className="sec-label" style={{ marginBottom: 10 }}>
          Free &amp; available <span style={{ color: 'var(--faint)', fontWeight: 500 }}>({free.length})</span>
        </div>
        {free.length === 0
          ? <div style={{ fontSize: 12.5, color: 'var(--faint)' }}>Everyone is currently assigned to a project.</div>
          : (
            <div className="grid" style={{ gridTemplateColumns: 'repeat(auto-fill,minmax(300px,1fr))' }}>
              {free.map((m) => <MemberCard key={m.id} m={m} />)}
            </div>
          )}
      </div>
    </div>
  )
}
