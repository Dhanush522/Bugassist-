import { useState, useEffect } from 'react'
import { useNavigate } from 'react-router-dom'
import { statsApi } from '../api/stats'
import { bugsApi } from '../api/bugs'
import { apiError } from '../api/client'
import { useAuth } from '../context/AuthContext'
import { useToast } from '../context/ToastContext'
import BugDetail from '../components/BugDetail'
import { Icon, PriorityPill, StatusPill, Empty, Spinner, fmtDate } from '../components/ui'

// Essential 10: the landing dashboard - the stat cards, recent activity and the
// bugs-by-priority chart. What you see changes a bit per role (devs get an "assigned to me" box).

// one clickable stat card at the top (clicking jumps to the filtered bug list)
function Stat({ k, v, foot, icon, color, onClick }) {
  return (
    <div className="stat" onClick={onClick}
      style={onClick ? { cursor: 'pointer' } : undefined}
      title={onClick ? 'View these bugs' : undefined}>
      <div className="spark" style={{ color: color || 'var(--accent)' }}><Icon name={icon || 'bug'} size={18} /></div>
      <div className="k">{k}</div>
      <div className="v" style={{ color: color || 'var(--ink)' }}>{v}</div>
      {foot && <div className="foot">{foot}</div>}
    </div>
  )
}

export default function Dashboard() {
  const { user } = useAuth()
  const { push } = useToast()
  const navigate = useNavigate()
  const [stats, setStats] = useState(null)
  const [bugs, setBugs] = useState([])
  const [openId, setOpenId] = useState(null)

  const load = () => {
    statsApi.dashboard().then(setStats).catch((e) => push(apiError(e), 'bad'))
    bugsApi.list().then(setBugs).catch(() => {})
  }
  useEffect(() => { load() }, [])

  if (!stats) return <Spinner />

  // a dev only cares about bugs that touch them (assigned or reported), not the whole pile.
  // admins see everything, and reporters already only get their own back from the API anyway
  const relevant = user.role === 'DEVELOPER'
    ? bugs.filter((b) => b.assignee?.id === user.id || b.reporter?.id === user.id)
    : bugs
  const recent = [...relevant].sort((a, b) => new Date(b.updatedAt) - new Date(a.updatedAt)).slice(0, 6)
  const myAssigned = user.role === 'DEVELOPER'
    ? bugs.filter((b) => b.assignee?.id === user.id && !['RESOLVED', 'CLOSED', 'DUPLICATE'].includes(b.status))
    : []
  const priorityOrder = [['Critical', 'var(--rose)'], ['High', '#f28f34'], ['Medium', 'var(--amber)'], ['Low', 'var(--blue)']]
  const maxP = Math.max(1, ...Object.values(stats.byPriority))

  return (
    <div>
      <div className="grid" style={{ gridTemplateColumns: 'repeat(auto-fit,minmax(190px,1fr))', marginBottom: 20 }}>
        <Stat k="Total bugs" v={stats.total} icon="bug" foot={user.role === 'REPORTER' ? 'reports you submitted' : 'across all projects'} onClick={() => navigate('/bugs')} />
        <Stat k="Open" v={stats.open} icon="folder" color="var(--warn)" foot="not yet resolved" onClick={() => navigate('/bugs?group=open')} />
        <Stat k="Resolved" v={stats.resolved} icon="check" color="var(--ok)" foot="fixed or closed" onClick={() => navigate('/bugs?group=resolved')} />
        <Stat k="Duplicates" v={stats.duplicate} icon="link" color="var(--muted)" foot="linked to originals" onClick={() => navigate('/bugs?status=DUPLICATE')} />
        <Stat k="Avg quality" v={stats.avgQuality} icon="spark" color="var(--teal)" foot="report completeness" onClick={() => navigate('/bugs')} />
      </div>

      {user.role === 'DEVELOPER' && (
        <div className="card" style={{ marginBottom: 20 }}>
          <h3 style={{ fontSize: 15, marginBottom: 4 }}>Assigned to you <span className="badge-n">{myAssigned.length}</span></h3>
          {myAssigned.length === 0 ? <div style={{ color: 'var(--faint)', fontSize: 13, padding: '8px 0' }}>Nothing assigned right now.</div> :
            myAssigned.map((b) => (
              <div key={b.id} onClick={() => setOpenId(b.id)} style={{ display: 'flex', alignItems: 'center', gap: 12, padding: '10px 0', borderBottom: '1px solid var(--line)', cursor: 'pointer' }}>
                <PriorityPill priority={b.priority} />
                <div style={{ flex: 1, fontWeight: 600, fontSize: 13.5 }}>{b.title}</div>
                <StatusPill status={b.status} />
                <span style={{ fontSize: 12, color: 'var(--faint)' }}>{fmtDate(b.createdAt)}</span>
              </div>
            ))}
        </div>
      )}

      <div style={{ display: 'grid', gridTemplateColumns: '1.4fr 1fr', gap: 20, alignItems: 'start' }}>
        <div className="card">
          <h3 style={{ fontSize: 15, marginBottom: 14 }}>Recent activity</h3>
          {recent.length === 0 ? <Empty title="No bugs yet" sub={user.role === 'REPORTER' ? 'Submit your first report to get started.' : 'Reports will appear here.'} /> :
            recent.map((b) => (
              <div key={b.id} onClick={() => setOpenId(b.id)} style={{ display: 'flex', alignItems: 'center', gap: 11, padding: '10px 0', borderBottom: '1px solid var(--line)', cursor: 'pointer' }}>
                <div style={{ flex: 1 }}>
                  <div style={{ fontWeight: 600, fontSize: 13.5 }}>{b.title}</div>
                  <div style={{ fontSize: 11.5, color: 'var(--faint)' }} className="mono">{b.reference} · {b.category}</div>
                </div>
                <PriorityPill priority={b.priority} />
                <StatusPill status={b.status} />
              </div>
            ))}
        </div>

        <div className="card">
          <h3 style={{ fontSize: 15, marginBottom: 14 }}>Bugs by priority</h3>
          <div className="hbar">
            {priorityOrder.map(([p, c]) => (
              <div className="col" key={p}>
                <div className="vl" style={{ color: c }}>{stats.byPriority[p] || 0}</div>
                <div className="bar" style={{ height: ((stats.byPriority[p] || 0) / maxP * 100) + '%', background: c }} />
                <div className="lb">{p}</div>
              </div>
            ))}
          </div>
          <div className="divider" />
          <div className="kv"><span className="k">Missing-info rate</span><span className="v">{stats.missingInfoRate}%</span></div>
          <div style={{ fontSize: 11.5, color: 'var(--faint)', marginTop: 6 }}>Share of reports lacking recommended detail (logs, evidence, environment).</div>
          <button className="btn sm" style={{ marginTop: 12 }} onClick={() => navigate('/report')}><Icon name="plus" size={14} />Report a bug</button>
        </div>
      </div>

      {openId && <BugDetail bugId={openId} onClose={() => setOpenId(null)} onChanged={load} />}
    </div>
  )
}
