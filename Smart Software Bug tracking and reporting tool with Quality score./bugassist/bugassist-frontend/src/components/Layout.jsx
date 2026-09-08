import { useState, useEffect, useRef } from 'react'
import { NavLink, Outlet, useLocation } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'
import { Avatar, RoleTag, Icon, fmtDate } from './ui'
import { ChatHelper } from './Modal'
import { membershipsApi } from '../api/memberships'
import { notificationsApi } from '../api/notifications'

// Essential 2 (+ Extra notifications bell): the shell around every page - sidebar, top bar,
// the bell. The sidebar menu is different per role, which is the visible half of role-based access.

// Essential 2: which menu items each role actually gets to see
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
  // PM handles projects, team (add/remove users is there) and analytics - no board for them
  PROJECT_MANAGER: [
    { to: '/', label: 'Dashboard', icon: 'dash', end: true },
    { to: '/report', label: 'Report a Bug', icon: 'plus' },
    { to: '/projects', label: 'Projects', icon: 'folder' },
    { to: '/team', label: 'Team', icon: 'users' },
    { to: '/analytics', label: 'Analytics', icon: 'chart' },
  ],
  // tester just watches the board and files bugs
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

// Extra: the bell in the top bar. Two things share it - project membership requests I
// need to confirm/decline, and general notifications. Polls every 30s so it stays fresh.
function NotificationBell() {
  const [requests, setRequests] = useState([])
  const [notes, setNotes] = useState([])
  const [open, setOpen] = useState(false)
  const [busyId, setBusyId] = useState(null)
  const ref = useRef(null)

  const load = () => {
    membershipsApi.myRequests().then(setRequests).catch(() => {})
    notificationsApi.list().then(setNotes).catch(() => {})
  }

  useEffect(() => {
    load()
    const t = setInterval(load, 30000)
    return () => clearInterval(t)
  }, [])

  // opening the bell marks notifications read (the membership count sticks around until I act on it)
  const toggle = () => {
    setOpen((o) => {
      const next = !o
      if (next) notificationsApi.readAll().then(load).catch(() => {})
      return next
    })
  }

  // click anywhere outside the dropdown -> close it
  useEffect(() => {
    const onDoc = (e) => { if (ref.current && !ref.current.contains(e.target)) setOpen(false) }
    document.addEventListener('mousedown', onDoc)
    return () => document.removeEventListener('mousedown', onDoc)
  }, [])

  const pending = requests.filter((r) => r.status === 'PENDING')
  const unread = notes.filter((n) => n.read === false).length
  const badge = pending.length + unread

  const act = async (id, kind) => {
    setBusyId(id)
    try {
      if (kind === 'confirm') await membershipsApi.confirm(id)
      else await membershipsApi.decline(id)
      await load()
    } catch { /* just swallow it - the reload below fixes the list anyway */ }
    finally { setBusyId(null) }
  }

  return (
    <div ref={ref} style={{ position: 'relative' }}>
      <button className="btn ghost" onClick={toggle}
        title="Notifications" style={{ position: 'relative', padding: '9px 11px' }}>
        <Icon name="alert" size={16} />
        {badge > 0 && (
          <span className="badge-n" style={{ position: 'absolute', top: -6, right: -6 }}>{badge}</span>
        )}
      </button>
      {open && (
        <div className="card" style={{
          position: 'absolute', right: 0, top: 'calc(100% + 8px)', width: 340, maxHeight: 420,
          overflowY: 'auto', zIndex: 50, padding: 12,
        }}>
          <div style={{ fontWeight: 700, fontSize: 13, marginBottom: 10 }}>Notifications</div>
          {pending.length === 0 && notes.length === 0 && (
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

          {notes.length > 0 && (
            <>
              <div style={{ fontSize: 11, fontWeight: 700, color: 'var(--faint)', textTransform: 'uppercase',
                letterSpacing: 0.5, margin: '12px 0 2px' }}>Recent</div>
              {notes.map((n) => {
                const body = (
                  <div style={{ fontSize: 12.5, color: 'var(--muted)' }}>
                    {n.message}
                    <span style={{ color: 'var(--faint)', marginLeft: 6 }}>· {fmtDate(n.createdAt)}</span>
                  </div>
                )
                return n.link ? (
                  // if a notification has a link, clicking it jumps there and shuts the dropdown
                  <NavLink key={n.id} to={n.link} onClick={() => setOpen(false)}
                    style={{ display: 'block', borderTop: '1px solid var(--line)', padding: '10px 0' }}>
                    {body}
                  </NavLink>
                ) : (
                  <div key={n.id} style={{ borderTop: '1px solid var(--line)', padding: '10px 0' }}>
                    {body}
                  </div>
                )
              })}
            </>
          )}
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
