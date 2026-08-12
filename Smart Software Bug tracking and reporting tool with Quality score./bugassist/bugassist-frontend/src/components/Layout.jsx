import { NavLink, Outlet, useLocation } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'
import { Avatar, RoleTag, Icon } from './ui'
import { ChatHelper } from './Modal'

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
  '/board': ['Board', 'Drag bugs across status columns'],
  '/report': ['Report a Bug', 'Submit a structured, high-quality bug report'],
  '/projects': ['Projects', 'Create and manage software projects'],
  '/team': ['Team', 'Developers, skills and workload'],
  '/analytics': ['Analytics', 'Resolution time, fix rates and workload'],
  '/profile': ['My Profile', 'Edit your details and skills'],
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
