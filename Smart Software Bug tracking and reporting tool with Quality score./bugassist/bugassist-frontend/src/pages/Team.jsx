import { useState, useEffect } from 'react'
import { usersApi } from '../api/users'
import { bugsApi } from '../api/bugs'
import { apiError } from '../api/client'
import { useToast } from '../context/ToastContext'
import { Avatar, Spinner } from '../components/ui'

export default function Team() {
  const { push } = useToast()
  const [devs, setDevs] = useState(null)
  const [bugs, setBugs] = useState([])

  useEffect(() => {
    usersApi.developers().then(setDevs).catch((e) => push(apiError(e), 'bad'))
    bugsApi.list().then(setBugs).catch(() => {})
  }, [])

  if (devs === null) return <Spinner />

  const open = (id) => bugs.filter((b) => b.assignee?.id === id && !['RESOLVED', 'CLOSED', 'DUPLICATE'].includes(b.status)).length
  const resolved = (id) => bugs.filter((b) => b.assignee?.id === id && ['RESOLVED', 'CLOSED'].includes(b.status)).length

  return (
    <div className="grid" style={{ gridTemplateColumns: 'repeat(auto-fill,minmax(300px,1fr))' }}>
      {devs.map((d) => (
        <div className="card" key={d.id}>
          <div style={{ display: 'flex', alignItems: 'center', gap: 12, marginBottom: 12 }}>
            <Avatar user={d} size={44} />
            <div><b style={{ fontSize: 15 }}>{d.name}</b><div style={{ fontSize: 12, color: 'var(--faint)' }}>{d.email}</div></div>
          </div>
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
  )
}
