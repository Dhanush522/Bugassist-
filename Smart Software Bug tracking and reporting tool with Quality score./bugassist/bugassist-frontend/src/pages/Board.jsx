import { useState, useEffect } from 'react'
import { bugsApi } from '../api/bugs'
import { apiError } from '../api/client'
import { useToast } from '../context/ToastContext'
import BugDetail from '../components/BugDetail'
import { Avatar, PriorityPill, Spinner, STATUS_LABEL } from '../components/ui'

// Essential 9: the kanban board. Drag a card into another column and it fires the status
// update. Columns left-to-right follow the status workflow order.
const COLUMNS = ['NEW', 'TRIAGED', 'IN_PROGRESS', 'RESOLVED', 'CLOSED']

export default function Board() {
  const { push } = useToast()
  const [bugs, setBugs] = useState(null)
  const [openId, setOpenId] = useState(null)
  const [dragId, setDragId] = useState(null)
  const [over, setOver] = useState(null)

  const load = () => bugsApi.list().then(setBugs).catch((e) => push(apiError(e), 'bad'))
  useEffect(() => { load() }, [])

  // Essential 9: card dropped on a column -> push the new status to the backend
  const drop = async (status) => {
    setOver(null)
    const id = dragId
    setDragId(null)
    if (!id) return
    const bug = bugs.find((b) => b.id === id)
    if (!bug || bug.status === status) return   // dropped back where it started, so don't bother
    try {
      await bugsApi.updateStatus(id, status)
      push(`Moved to ${STATUS_LABEL[status]}`, 'info')
      load()
    } catch (e) { push(apiError(e), 'bad') }
  }

  if (bugs === null) return <Spinner />

  return (
    <div>
      <div style={{ fontSize: 12.5, color: 'var(--faint)', marginBottom: 12 }}>
        Drag a card to a new column to update its status. Click a card to open it.
      </div>
      <div className="kanban">
        {COLUMNS.map((status) => {
          const items = bugs.filter((b) => b.status === status)
          return (
            <div key={status}
              className={'kcol' + (over === status ? ' over' : '')}
              onDragOver={(e) => { e.preventDefault(); setOver(status) }}
              onDragLeave={() => setOver((s) => (s === status ? null : s))}
              onDrop={() => drop(status)}>
              <div className="kcol-head">
                <span>{STATUS_LABEL[status]}</span>
                <span className="badge-n" style={{ background: 'var(--panel2)', color: 'var(--muted)' }}>{items.length}</span>
              </div>
              <div className="kcol-body">
                {items.map((b) => (
                  <div key={b.id} className="kcard" draggable
                    onDragStart={() => setDragId(b.id)}
                    onDragEnd={() => { setDragId(null); setOver(null) }}
                    onClick={() => setOpenId(b.id)}>
                    <div style={{ fontSize: 11, color: 'var(--faint)' }} className="mono">{b.reference}</div>
                    <div style={{ fontSize: 13, fontWeight: 600, margin: '3px 0 7px' }}>{b.title}</div>
                    <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
                      <PriorityPill priority={b.priority} />
                      <div style={{ marginLeft: 'auto' }}>
                        {b.assignee ? <Avatar user={b.assignee} size={22} /> : <span style={{ fontSize: 11, color: 'var(--faint)' }}>—</span>}
                      </div>
                    </div>
                  </div>
                ))}
                {items.length === 0 && <div style={{ fontSize: 12, color: 'var(--faint)', padding: '8px 2px' }}>Empty</div>}
              </div>
            </div>
          )
        })}
      </div>
      {openId && <BugDetail bugId={openId} onClose={() => setOpenId(null)} onChanged={load} />}
    </div>
  )
}
