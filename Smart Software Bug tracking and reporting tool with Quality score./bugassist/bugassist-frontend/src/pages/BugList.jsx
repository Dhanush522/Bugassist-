import { useState, useEffect } from 'react'
import { useSearchParams } from 'react-router-dom'
import { bugsApi } from '../api/bugs'
import { projectsApi } from '../api/projects'
import { apiError } from '../api/client'
import { useAuth } from '../context/AuthContext'
import { useToast } from '../context/ToastContext'
import BugDetail from '../components/BugDetail'
import {
  Icon, Avatar, PriorityPill, StatusPill, Empty, Spinner, fmtDate, qualityColor, STATUS_LABEL,
} from '../components/ui'
import { STATUSES } from '../constants'

// Essential 8: the searchable, filterable bug list. Search box + status/priority/project
// dropdowns + "assigned to me", all filtered client-side. Also has the Optional CSV export button.
export default function BugList() {
  const { user } = useAuth()
  const { push } = useToast()
  const [bugs, setBugs] = useState(null)
  const [projects, setProjects] = useState([])
  const [openId, setOpenId] = useState(null)

  const [params] = useSearchParams()
  const [q, setQ] = useState('')
  const [fStatus, setFStatus] = useState(params.get('status') || '')
  const [fPriority, setFPriority] = useState(params.get('priority') || '')
  const [fProject, setFProject] = useState(params.get('project') || '')
  const [group, setGroup] = useState(params.get('group') || '')   // '', 'open', 'resolved'
  const [onlyMine, setOnlyMine] = useState(false)

  const load = () => {
    bugsApi.list().then(setBugs).catch((e) => push(apiError(e), 'bad'))
  }
  // Optional (stretch): grab the CSV blob and force a download
  const exportCsv = async () => {
    try {
      const blob = await bugsApi.exportCsv()
      const url = URL.createObjectURL(blob)
      const a = document.createElement('a')
      a.href = url; a.download = 'bugs.csv'; a.click()
      URL.revokeObjectURL(url)
    } catch (e) { push(apiError(e), 'bad') }
  }
  useEffect(() => {
    load()
    projectsApi.list().then(setProjects).catch(() => {})
  }, [])

  if (bugs === null) return <Spinner />

  // Essential 8: run every active filter + the search text over the list, newest first
  const filtered = bugs.filter((b) => {
    if (group === 'open' && ['RESOLVED', 'CLOSED', 'DUPLICATE'].includes(b.status)) return false
    if (group === 'resolved' && !['RESOLVED', 'CLOSED'].includes(b.status)) return false
    if (fStatus && b.status !== fStatus) return false
    if (fPriority && b.priority !== fPriority.toUpperCase()) return false
    if (fProject && b.projectId !== fProject) return false
    if (onlyMine && user.role === 'DEVELOPER' && b.assignee?.id !== user.id) return false
    if (q) {
      const s = `${b.title} ${b.description} ${b.category}`.toLowerCase()
      if (!s.includes(q.toLowerCase())) return false
    }
    return true
  })
    // keep newest first no matter which filters are applied
    .sort((a, b) => new Date(b.createdAt) - new Date(a.createdAt))

  return (
    <div>
      <div className="filterbar">
        <div className="search">
          <Icon name="search" size={16} />
          <input className="inp" placeholder="Search bugs by title, text or category…" value={q} onChange={(e) => setQ(e.target.value)} />
        </div>
        <select className="sel" style={{ width: 150 }} value={fStatus} onChange={(e) => setFStatus(e.target.value)}>
          <option value="">All statuses</option>
          {STATUSES.map((s) => <option key={s.value} value={s.value}>{s.label}</option>)}
        </select>
        <select className="sel" style={{ width: 150 }} value={fPriority} onChange={(e) => setFPriority(e.target.value)}>
          <option value="">All priorities</option>
          {['Critical', 'High', 'Medium', 'Low'].map((p) => <option key={p}>{p}</option>)}
        </select>
        <select className="sel" style={{ width: 170 }} value={fProject} onChange={(e) => setFProject(e.target.value)}>
          <option value="">All projects</option>
          {projects.map((p) => <option key={p.id} value={p.id}>{p.projectKey}</option>)}
        </select>
        {user.role === 'DEVELOPER' && (
          <button className={'btn sm' + (onlyMine ? ' pri' : '')} onClick={() => setOnlyMine((m) => !m)}>Assigned to me</button>
        )}
        {group && (
          <button className="btn sm pri" onClick={() => setGroup('')}>
            {group === 'open' ? 'Open' : 'Resolved'} only ✕
          </button>
        )}
        <button className="btn sm" onClick={exportCsv}><Icon name="chart" size={14} />Export CSV</button>
      </div>

      <div className="card" style={{ padding: 0, overflow: 'hidden' }}>
        {filtered.length === 0 ? <Empty title="No bugs match your filters" sub="Try clearing search or filters." /> : (
          <table className="tbl">
            <thead>
              <tr>
                <th style={{ width: 80 }}>ID</th><th>Title</th><th style={{ width: 90 }}>Project</th>
                <th style={{ width: 110 }}>Priority</th><th style={{ width: 120 }}>Status</th>
                <th style={{ width: 90 }}>Quality</th><th style={{ width: 130 }}>Assignee</th><th style={{ width: 80 }}>Age</th>
              </tr>
            </thead>
            <tbody>
              {filtered.map((b) => (
                <tr key={b.id} onClick={() => setOpenId(b.id)}>
                  <td className="bug-id mono">{b.reference}</td>
                  <td>
                    <div className="bug-title">{b.title}</div>
                    <div style={{ fontSize: 11.5, color: 'var(--faint)' }}>{b.category || 'Uncategorised'}</div>
                  </td>
                  <td><span className="chip" style={{ fontSize: 11 }}>{b.projectKey}</span></td>
                  <td><PriorityPill priority={b.priority} /></td>
                  <td><StatusPill status={b.status} /></td>
                  <td>
                    <div style={{ display: 'flex', alignItems: 'center', gap: 7 }}>
                      <div className="qmeter" style={{ width: 44 }}><span style={{ width: b.quality + '%', background: qualityColor(b.quality) }} /></div>
                      <span style={{ fontSize: 12, fontWeight: 700 }}>{b.quality}</span>
                    </div>
                  </td>
                  <td>{b.assignee ? (
                    <div style={{ display: 'flex', alignItems: 'center', gap: 7 }}>
                      <Avatar user={b.assignee} size={24} />
                      <span style={{ fontSize: 12 }}>{b.assignee.name.split(' ')[0]}</span>
                    </div>
                  ) : <span style={{ color: 'var(--faint)', fontSize: 12 }}>Unassigned</span>}</td>
                  <td style={{ fontSize: 12, color: 'var(--faint)' }}>{fmtDate(b.createdAt)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </div>
      <div style={{ marginTop: 10, fontSize: 12, color: 'var(--faint)' }}>{filtered.length} bug{filtered.length !== 1 ? 's' : ''}</div>

      {openId && <BugDetail bugId={openId} onClose={() => setOpenId(null)} onChanged={load} />}
    </div>
  )
}
