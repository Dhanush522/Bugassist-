import { useState, useEffect } from 'react'
import { projectsApi } from '../api/projects'
import { apiError } from '../api/client'
import { useToast } from '../context/ToastContext'
import { Modal } from '../components/Modal'
import { Icon, Spinner } from '../components/ui'

export default function Projects() {
  const { push } = useToast()
  const [projects, setProjects] = useState(null)
  const [show, setShow] = useState(false)
  const [name, setName] = useState('')
  const [key, setKey] = useState('')
  const [desc, setDesc] = useState('')
  const [busy, setBusy] = useState(false)

  const load = () => projectsApi.list().then(setProjects).catch((e) => push(apiError(e), 'bad'))
  useEffect(() => { load() }, [])

  const create = async () => {
    if (!name.trim() || !key.trim()) { push('Project needs a name and a short key', 'bad'); return }
    setBusy(true)
    try {
      await projectsApi.create(key.trim().toUpperCase().slice(0, 6), name.trim(), desc.trim())
      push('Project created', 'ok')
      setShow(false); setName(''); setKey(''); setDesc('')
      load()
    } catch (e) { push(apiError(e), 'bad') }
    finally { setBusy(false) }
  }

  if (projects === null) return <Spinner />

  return (
    <div>
      <div style={{ display: 'flex', justifyContent: 'flex-end', marginBottom: 14 }}>
        <button className="btn pri" onClick={() => setShow(true)}><Icon name="plus" size={15} />New project</button>
      </div>
      <div className="grid" style={{ gridTemplateColumns: 'repeat(auto-fill,minmax(280px,1fr))' }}>
        {projects.map((p) => (
          <div className="card" key={p.id}>
            <div style={{ display: 'flex', alignItems: 'center', gap: 10, marginBottom: 8 }}>
              <span className="chip" style={{ fontWeight: 700, color: 'var(--amber)' }}>{p.projectKey}</span>
              <b style={{ fontSize: 15 }}>{p.name}</b>
            </div>
            <p style={{ fontSize: 12.5, color: 'var(--muted)', margin: '0 0 12px' }}>{p.description || 'No description.'}</p>
            <div style={{ display: 'flex', gap: 16, fontSize: 12 }}>
              <span><b style={{ fontSize: 16 }}>{p.bugCount}</b> <span style={{ color: 'var(--faint)' }}>bugs</span></span>
              <span><b style={{ fontSize: 16, color: 'var(--warn)' }}>{p.openCount}</b> <span style={{ color: 'var(--faint)' }}>open</span></span>
            </div>
          </div>
        ))}
      </div>

      {show && (
        <Modal title="Create project" icon="folder" onClose={() => setShow(false)}
          foot={<>
            <button className="btn ghost" onClick={() => setShow(false)}>Cancel</button>
            <button className="btn pri" onClick={create} disabled={busy}>{busy ? 'Creating…' : 'Create'}</button>
          </>}>
          <div className="field">
            <label>Project name <span className="req">*</span></label>
            <input className="inp" value={name} onChange={(e) => setName(e.target.value)} placeholder="e.g. ShopFlow E-Commerce" />
          </div>
          <div className="field">
            <label>Short key <span className="req">*</span></label>
            <input className="inp mono" value={key} onChange={(e) => setKey(e.target.value.toUpperCase())} placeholder="SHOP" maxLength={6} />
            <div className="hint">Used in bug IDs, e.g. SHOP-042.</div>
          </div>
          <div className="field">
            <label>Description</label>
            <textarea className="ta" value={desc} onChange={(e) => setDesc(e.target.value)} placeholder="What is this project?" />
          </div>
        </Modal>
      )}
    </div>
  )
}
