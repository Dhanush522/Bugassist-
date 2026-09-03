// my grab-bag of little shared bits - icons, role/status/priority pills, avatars, the
// quality ring (Essential 7) etc. Nearly every page imports something out of here so I
// wasn't copy-pasting the same SVGs and pill markup everywhere.

export function Icon({ name, size = 17 }) {
  const p = {
    width: size, height: size, viewBox: '0 0 24 24', fill: 'none',
    stroke: 'currentColor', strokeWidth: 2, strokeLinecap: 'round', strokeLinejoin: 'round',
  }
  const paths = {
    dash: <><rect x="3" y="3" width="7" height="9"/><rect x="14" y="3" width="7" height="5"/><rect x="14" y="12" width="7" height="9"/><rect x="3" y="16" width="7" height="5"/></>,
    bug: <><path d="m8 2 1.88 1.88M14.12 3.88 16 2M9 7.13v-1a3 3 0 1 1 6 0v1"/><path d="M12 20c-3.3 0-6-2.7-6-6v-3a4 4 0 0 1 4-4h4a4 4 0 0 1 4 4v3c0 3.3-2.7 6-6 6"/><path d="M12 20v-9M6.53 9C4.6 8.8 3 7.1 3 5M6 13H2M3 21c0-2.1 1.7-3.9 3.8-4M20.97 5c0 2.1-1.6 3.8-3.5 4M22 13h-4M17.2 17c2.1.1 3.8 1.9 3.8 4"/></>,
    plus: <><path d="M12 5v14M5 12h14"/></>,
    folder: <><path d="M20 20a2 2 0 0 0 2-2V8a2 2 0 0 0-2-2h-7.9a2 2 0 0 1-1.69-.9L9.6 3.9A2 2 0 0 0 7.93 3H4a2 2 0 0 0-2 2v13a2 2 0 0 0 2 2Z"/></>,
    users: <><path d="M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2"/><circle cx="9" cy="7" r="4"/><path d="M22 21v-2a4 4 0 0 0-3-3.87M16 3.13a4 4 0 0 1 0 7.75"/></>,
    chart: <><path d="M3 3v18h18"/><rect x="7" y="10" width="3" height="7"/><rect x="12" y="6" width="3" height="11"/><rect x="17" y="13" width="3" height="4"/></>,
    logout: <><path d="M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4M16 17l5-5-5-5M21 12H9"/></>,
    search: <><circle cx="11" cy="11" r="8"/><path d="m21 21-4.3-4.3"/></>,
    chat: <><path d="M7.9 20A9 9 0 1 0 4 16.1L2 22Z"/></>,
    check: <><path d="M20 6 9 17l-5-5"/></>,
    x: <><path d="M18 6 6 18M6 6l12 12"/></>,
    alert: <><path d="m21.7 18-8-14a2 2 0 0 0-3.4 0l-8 14A2 2 0 0 0 4 21h16a2 2 0 0 0 1.7-3Z"/><path d="M12 9v4M12 17h.01"/></>,
    spark: <><path d="M12 3v18M3 12h18"/></>,
    clock: <><circle cx="12" cy="12" r="10"/><path d="M12 6v6l4 2"/></>,
    link: <><path d="M10 13a5 5 0 0 0 7.5.5l3-3a5 5 0 0 0-7-7l-1.8 1.7"/><path d="M14 11a5 5 0 0 0-7.5-.5l-3 3a5 5 0 0 0 7 7l1.7-1.7"/></>,
    lightbulb: <><path d="M15 14c.2-1 .7-1.7 1.5-2.5C17.7 10.2 18 9 18 8a6 6 0 0 0-12 0c0 1 .2 2.2 1.5 3.5.7.7 1.3 1.5 1.5 2.5M9 18h6M10 22h4"/></>,
  }
  return <svg {...p} className="ico">{paths[name] || null}</svg>
}

export function initials(name = '') {
  return name.split(' ').map((w) => w[0]).slice(0, 2).join('').toUpperCase()
}

export function Avatar({ user, size = 32 }) {
  if (!user) return null
  return (
    <div className="av" style={{ width: size, height: size, background: user.color || '#5b9bf7', fontSize: size * 0.4 }}>
      {initials(user.name)}
    </div>
  )
}

const ROLE_LABEL = {
  ADMIN: 'Admin', PROJECT_MANAGER: 'Manager', DEVELOPER: 'Developer',
  TESTER: 'Tester', REPORTER: 'Reporter',
}

export function RoleTag({ role }) {
  const key = (role || '').toUpperCase()
  const cls = key.toLowerCase().replace(/_/g, '-')
  const label = ROLE_LABEL[key] || (key.charAt(0) + key.slice(1).toLowerCase())
  return <span className={`role-tag r-${cls}`}>{label}</span>
}

export function PriorityPill({ priority }) {
  const p = (priority || 'LOW').toLowerCase()
  const label = p.charAt(0).toUpperCase() + p.slice(1)
  return <span className={`pill p-${p}`}><span className="dot" />{label}</span>
}

export const STATUS_LABEL = {
  NEW: 'New', TRIAGED: 'Triaged', IN_PROGRESS: 'In Progress',
  RESOLVED: 'Resolved', CLOSED: 'Closed', DUPLICATE: 'Duplicate',
}

export function StatusPill({ status }) {
  const s = (status || 'NEW').toLowerCase()
  return <span className={`pill s-${s}`}>{STATUS_LABEL[status] || status}</span>
}

// Essential 7: green/teal/amber/red for the quality score, same thresholds everywhere
export function qualityColor(score) {
  return score >= 85 ? 'var(--ok)' : score >= 65 ? 'var(--teal)' : score >= 45 ? 'var(--warn)' : 'var(--bad)'
}

// Essential 7: the circular quality gauge - just an SVG circle I animate the dash offset on
export function QualityRing({ score, size = 64 }) {
  const color = qualityColor(score)
  const r = (size - 8) / 2
  const c = 2 * Math.PI * r
  const off = c * (1 - score / 100)
  return (
    <div className="qring" style={{ width: size, height: size }}>
      <svg width={size} height={size} style={{ position: 'absolute', transform: 'rotate(-90deg)' }}>
        <circle cx={size / 2} cy={size / 2} r={r} fill="none" stroke="var(--panel2)" strokeWidth="6" />
        <circle cx={size / 2} cy={size / 2} r={r} fill="none" stroke={color} strokeWidth="6"
          strokeDasharray={c} strokeDashoffset={off} strokeLinecap="round"
          style={{ transition: 'stroke-dashoffset .6s' }} />
      </svg>
      <b style={{ color, fontSize: size * 0.27 }}>{score}</b>
    </div>
  )
}

export function Empty({ icon = 'bug', title, sub }) {
  return (
    <div className="empty">
      <div className="big"><Icon name={icon} size={40} /></div>
      <div style={{ fontWeight: 700, color: 'var(--muted)', fontSize: 15 }}>{title}</div>
      {sub && <div style={{ marginTop: 5, fontSize: 13 }}>{sub}</div>}
    </div>
  )
}

export function Spinner() {
  return <div className="center-load"><div className="spinner" /></div>
}

// turns an ISO date into "today"/"yesterday"/"3d ago" so lists don't show ugly timestamps
export function fmtDate(iso) {
  if (!iso) return '—'
  const ts = new Date(iso).getTime()
  const diff = (Date.now() - ts) / 86400000
  if (diff < 1) return 'today'
  if (diff < 2) return 'yesterday'
  if (diff < 7) return Math.floor(diff) + 'd ago'
  return new Date(ts).toLocaleDateString(undefined, { month: 'short', day: 'numeric' })
}
