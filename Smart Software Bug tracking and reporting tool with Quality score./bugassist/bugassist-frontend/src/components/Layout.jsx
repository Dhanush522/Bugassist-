import { useState, useEffect, useRef } from 'react'
import { NavLink, Outlet, useLocation } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'
import { Avatar, RoleTag, Icon, fmtDate } from './ui'
import { ChatHelper } from './Modal'
import { membershipsApi } from '../api/memberships'

const NAV_BY_ROLE = {
  ADMIN: [
    { to: '/', label: 'Dashboard', icon: 'dash', end: true },
    { to: '/bugs', label: 'All Bugs', icon: 'bug' },
    { to: '/board', label: 'Board', icon: 'dash' },
    { to: '/report', label: 'Report a Bug', icon: 'plus' },
    { to: '/projects', label: 'Projects', icon: 'folder' },
    { to: '/team', label: 'Team', icon: 'users' },
    { to: '/analytics', label: 'Analytics', icon: 'chart' },
  ],
  // pm can run the board, projects, teams (add/remove users lives there) and analytics
  PROJECT_MANAGER: [
    { to: '/', label: 'Dashboard', icon: 'dash', end: true },
    { to: '/board', label: 'Board', icon: 'dash' },
    { to: '/report', label: 'Report a Bug', icon: 'plus' },
    { to: '/projects', label: 'Projects', icon: 'folder' },
    { to: '/team', label: 'Team', icon: 'users' },
    { to: '/analytics', label: 'Analytics', icon: 'chart' },
  ],
  // qa/tester can watch the board and file bugs
  TESTER: [
    { to: '/', label: 'Dashboard', icon: 'dash', end: true },
    { to: '/board', label: 'Board', icon: 'dash' },
    { to: '/report', label: 'Report a Bug', icon: 'plus' },
  ],
  DEVELOPER: [
    { to: '/', label: 'Dashboard', icon: 'dash', end: true },
    { to: '/bugs', label: 'Assigned & All', icon: 'bug' },
    { to: '/board', label: 'Board', icon: 'dash' },
    { to: '/report', label: 'Report a Bug', icon: 'plus' },
    { to: '/analytics', label: 'Analytics', icon: 'chart' },
  ],
  REPORTER: [
    { to: '/', label: 'Dashboard', icon: 'dash', end: true },
    { to: '/bugs', label: 'My Reports', icon: 'bug' },
    { to: '/report', label: 'Report a Bug', icon: 'plus' },
  ],
}

const TITLES = {
  '/': ['Dashboard', 'Overview of activity and triage'],
  '/bugs': ['Bugs', 'Browse, search and manage reports'],
  '/board': ['Board', 'Drag bugs across statuses'],
  '/report': ['Report a Bug', 'Submit a structured, high-quality bug report'],
  '/projects': ['Projects', 'Create and manage software projects'],
  '/team': ['Team', 'Developers, skills and workload'],
  '/analytics': ['Analytics', 'Detailed triage and quality statistics'],
  '/profile': ['My Profile', 'Edit your details and skills'],
}

function NotificationBell() {
  const [requests, setRequests] = useState([])
  const [open, setOpen] = useState(false)
  const [busyId, setBusyId] = useState(null)
  const ref = useRef(null)

  const load = () =>
    membershipsApi.myRequests().then(setRequests).catch(() => {})

  useEffect(() => {
    load()
    const t = setInterval(load, 30000)
    return () => clearInterval(t)
  }, [])

  // any click outside the bell dropdown should close it
  useEffect(() => {
    const onDoc = (e) => { if (ref.current && !ref.current.contains(e.target)) setOpen(false) }
    document.addEventListener('mousedown', onDoc)
    return () => document.removeEventListener('mousedown', onDoc)
  }, [])

  const pending = requests.filter((r) => r.status === 'PENDING')

  const act = async (id, kind) => {
    setBusyId(id)
    try {
      if (kind === 'confirm') await membershipsApi.confirm(id)
      else await membershipsApi.decline(id)
      await load()
    } catch { /* swallow it, the reload below sorts the list out anyway */ }
    finally { setBusyId(null) }
  }

  return (
    <div ref={ref} style={{ position: 'relative' }}>
      <button className="btn ghost" onClick={() => setOpen((o) => !o)}
        title="Notifications" style={{ position: 'relative', padding: '9px 11px' }}>
        <Icon name="alert" size={16} />
        {pending.length > 0 && (
          <span className="badge-n" style={{ position: 'absolute', top: -6, right: -6 }}>{pending.length}</span>
        )}
      </button>
      {open && (
        <div className="card" style={{
          position: 'absolute', right: 0, top: 'calc(100% + 8px)', width: 340, maxHeight: 420,
          overflowY: 'auto', zIndex: 50, padding: 12,
        }}>
          <div style={{ fontWeight: 700, fontSize: 13, marginBottom: 10 }}>Notifications</div>
          {pending.length === 0 && (
            <div style={{ fontSize: 12.5, color: 'var(--faint)', padding: '6px 2px' }}>
              You have no pending membership changes.
            </div>
          )}
          {pending.map((r) => (
            <div key={r.id} style={{ borderTop: '1px solid var(--line)', padding: '10px 0' }}>
              <div style={{ fontSize: 12.5, color: 'var(--muted)', marginBottom: 8 }}>
                You have been <b style={{ color: 'var(--ink)' }}>
                  {r.action === 'ADD' ? 'ADDED to' : 'REMOVED from'}</b>{' '}
                <b style={{ color: 'var(--ink)' }}>{r.projectName}</b> by {r.initiatedByName} · {fmtDate(r.createdAt)}
              </div>
              <div style={{ display: 'flex', gap: 8 }}>
                <button className="btn pri sm" disabled={busyId === r.id} onClick={() => act(r.id, 'confirm')}>
                  <Icon name="check" size={13} />Confirm
                </button>
                <button className="btn ghost sm" disabled={busyId === r.id} onClick={() => act(r.id, 'decline')}>
                  <Icon name="x" size={13} />Decline
                </button>
              </div>
            </div>
          ))}
        </div>
      )}
    </div>
  )
}

export default function Layout() {
  const { user, logout } = useAuth()
  const location = useLocation()
  const nav = NAV_BY_ROLE[user.role] || NAV_BY_ROLE.REPORTER
  const base = '/' + (location.pathname.split('/')[1] || '')
  const [title, sub] = TITLES[base] || TITLES['/']

  return (
    <div className="app">
      <aside className="side">
        <div className="brand">
          <div className="logo">B</div>
          <div><b>BugAssist</b><small>bug tracking &amp; triage</small></div>
        </div>
        <nav className="nav">
          <div className="lbl">Menu</div>
          {nav.map((n) => (
            <NavLink key={n.to} to={n.to} end={n.end} className={({ isActive }) => (isActive ? 'on' : '')}>
              <Icon name={n.icon} />{n.label}
            </NavLink>
          ))}
        </nav>
        <div className="who">
          <NavLink to="/profile" title="Edit your profile"
            style={{ display: 'flex', alignItems: 'center', gap: 10, flex: 1, minWidth: 0 }}>
            <Avatar user={user} />
            <div className="meta"><b>{user.name}</b><span><RoleTag role={user.role} /></span></div>
          </NavLink>
          <button className="exit" onClick={logout} title="Sign out"><Icon name="logout" size={16} /></button>
        </div>
      </aside>

      <div className="main">
        <div className="top">
          <div><h2>{title}</h2><div className="sub">{sub}</div></div>
          <div className="grow" />
          <NotificationBell />
          {base !== '/report' && (
            <NavLink to="/report" className="btn pri"><Icon name="plus" size={15} />New Bug</NavLink>
          )}
        </div>
        <div className="content">
          <Outlet />
        </div>
      </div>

      <ChatHelper />
    </div>
  )
}
