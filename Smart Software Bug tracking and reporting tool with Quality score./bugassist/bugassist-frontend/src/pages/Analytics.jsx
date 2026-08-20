import { useState, useEffect } from 'react'
import { statsApi } from '../api/stats'
import { apiError } from '../api/client'
import { useToast } from '../context/ToastContext'
import { Icon, Avatar, Spinner } from '../components/ui'

function Stat({ k, v, foot, icon, color }) {
  return (
    <div className="stat">
      <div className="spark" style={{ color: color || 'var(--amber)' }}><Icon name={icon || 'bug'} size={18} /></div>
      <div className="k">{k}</div>
      <div className="v" style={{ color: color || 'var(--ink)' }}>{v}</div>
      {foot && <div className="foot">{foot}</div>}
    </div>
  )
}

export default function Analytics() {
  const { push } = useToast()
  const [a, setA] = useState(null)

  useEffect(() => {
    statsApi.analytics().then(setA).catch((e) => push(apiError(e), 'bad'))
  }, [])

  if (!a) return <Spinner />

  const priorityColors = { Critical: 'var(--rose)', High: '#f28f34', Medium: 'var(--amber)', Low: 'var(--blue)' }
  const cats = Object.entries(a.bugsByCategory).sort((x, y) => y[1] - x[1])
  const maxCat = Math.max(1, ...cats.map(([, n]) => n))

  return (
    <div>
      <div className="grid" style={{ gridTemplateColumns: 'repeat(auto-fit,minmax(190px,1fr))', marginBottom: 20 }}>
        <Stat k="Avg resolution time" v={a.avgResolutionDays + 'd'} icon="clock" color="var(--blue)" foot="created → resolved" />
        <Stat k="Duplicate rate" v={a.duplicateRate + '%'} icon="link" color="var(--muted)" foot="of all reports" />
        <Stat k="Missing-info rate" v={a.missingInfoRate + '%'} icon="alert" color="var(--warn)" foot="lacking recommended detail" />
        <Stat k="Avg quality score" v={a.avgQuality} icon="spark" color="var(--teal)" foot="report completeness" />
      </div>

      <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 20, alignItems: 'start' }}>
        <div className="card">
          <h3 style={{ fontSize: 15, marginBottom: 14 }}>Fix rate by priority</h3>
          {['Critical', 'High', 'Medium', 'Low'].map((p) => (
            <div key={p} style={{ marginBottom: 12 }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', fontSize: 12.5, marginBottom: 5 }}>
                <span>{p}</span><b>{a.fixRateByPriority[p] ?? 0}%</b>
              </div>
              <div className="qmeter"><span style={{ width: (a.fixRateByPriority[p] ?? 0) + '%', background: priorityColors[p] }} /></div>
            </div>
          ))}
        </div>

        <div className="card">
          <h3 style={{ fontSize: 15, marginBottom: 14 }}>Bugs by category</h3>
          {cats.length === 0 ? <div style={{ color: 'var(--faint)', fontSize: 13 }}>No categorised bugs yet.</div> :
            cats.map(([c, n]) => (
              <div key={c} style={{ marginBottom: 11 }}>
                <div style={{ display: 'flex', justifyContent: 'space-between', fontSize: 12.5, marginBottom: 5 }}>
                  <span>{c}</span><b>{n}</b>
                </div>
                <div className="qmeter"><span style={{ width: (n / maxCat * 100) + '%', background: 'var(--violet)' }} /></div>
              </div>
            ))}
        </div>
      </div>

      <div className="card" style={{ marginTop: 20 }}>
        <h3 style={{ fontSize: 15, marginBottom: 14 }}>Developer workload</h3>
        <table className="tbl">
          <thead><tr><th>Developer</th><th>Open</th><th>Resolved</th></tr></thead>
          <tbody>
            {Object.entries(a.developerWorkload).map(([name, w]) => (
              <tr key={name} style={{ cursor: 'default' }}>
                <td>{name}</td>
                <td><b style={{ color: 'var(--warn)' }}>{w.open}</b></td>
                <td><b style={{ color: 'var(--ok)' }}>{w.resolved}</b></td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  )
}
