import { useState, useEffect } from 'react'
import { bugsApi } from '../api/bugs'
import { usersApi } from '../api/users'
import { apiError } from '../api/client'
import { useAuth } from '../context/AuthContext'
import { useToast } from '../context/ToastContext'
import { Modal } from './Modal'
import {
  Icon, Avatar, PriorityPill, StatusPill, QualityRing, Spinner, fmtDate, STATUS_LABEL,
} from './ui'
import { STATUSES } from '../constants'

export default function BugDetail({ bugId, onClose, onChanged }) {
  const { user } = useAuth()
  const { push } = useToast()
  const [bug, setBug] = useState(null)
  const [priority, setPriority] = useState(null)
  const [developers, setDevelopers] = useState([])
  const [tab, setTab] = useState('details')
  const [comment, setComment] = useState('')

  const canManage = user.role === 'ADMIN' || user.role === 'DEVELOPER'
  const isAdmin = user.role === 'ADMIN'

  const load = () => bugsApi.get(bugId).then(setBug).catch((e) => { push(apiError(e), 'bad'); onClose() })

  useEffect(() => { load() }, [bugId])
  useEffect(() => {
    // Explainable priority (desirable req #4) — loaded for developers/admins.
    if (canManage && !priority) {
      bugsApi.priority(bugId).then(setPriority).catch(() => {})
      if (isAdmin) usersApi.developers().then(setDevelopers).catch(() => {})
    }
  }, [bugId])

  const refresh = () => { load(); onChanged && onChanged() }

  const setStatus = async (status) => {
    try { await bugsApi.updateStatus(bugId, status); push(`Status updated to ${STATUS_LABEL[status]}`, 'info'); refresh() }
    catch (e) { push(apiError(e), 'bad') }
  }
  const assign = async (developerId) => {
    try {
      await bugsApi.assign(bugId, developerId || null)
      const dev = developers.find((d) => d.id === developerId)
      push(dev ? `Assigned to ${dev.name.split(' ')[0]}` : 'Unassigned', 'info'); refresh()
    } catch (e) { push(apiError(e), 'bad') }
  }
  const addComment = async () => {
    if (!comment.trim()) return
    try { await bugsApi.addComment(bugId, comment.trim()); setComment(''); refresh() }
    catch (e) { push(apiError(e), 'bad') }
  }
  const openAttachment = async (att) => {
    try {
      const blob = await bugsApi.attachmentBlob(bugId, att.id)
      window.open(URL.createObjectURL(blob), '_blank')
    } catch (e) { push(apiError(e), 'bad') }
  }
  const addEvidence = async (fileList) => {
    for (const file of Array.from(fileList)) {
      try { await bugsApi.uploadAttachment(bugId, file) }
      catch (e) { push(`Could not upload ${file.name}: ${apiError(e)}`, 'bad') }
    }
    refresh()
  }

  if (!bug) {
    return <Modal title="Loading…" onClose={onClose}><Spinner /></Modal>
  }

  const foot = !canManage
    ? <button className="btn" onClick={onClose}>Close</button>
    : (
      <>
        <button className="btn" onClick={onClose}>Close</button>
        {bug.status !== 'RESOLVED' && <button className="btn" onClick={() => setStatus('RESOLVED')}><Icon name="check" size={14} />Mark resolved</button>}
        {bug.status !== 'IN_PROGRESS' && bug.status !== 'RESOLVED' && <button className="btn pri" onClick={() => setStatus('IN_PROGRESS')}>Start work</button>}
      </>
    )

  return (
    <Modal wide title={`${bug.reference} · ${bug.title}`} icon="bug" onClose={onClose} foot={foot}>
      <div style={{ display: 'flex', gap: 10, flexWrap: 'wrap', marginBottom: 14, alignItems: 'center' }}>
        <PriorityPill priority={bug.priority} />
        <StatusPill status={bug.status} />
        <span className="chip">{bug.category || 'Uncategorised'}</span>
        <span className="chip">{bug.projectKey}</span>
        <div style={{ marginLeft: 'auto', display: 'flex', alignItems: 'center', gap: 8 }}>
          <Avatar user={bug.reporter} size={22} />
          <span style={{ fontSize: 12, color: 'var(--faint)' }}>reported by {bug.reporter?.name}, {fmtDate(bug.createdAt)}</span>
        </div>
      </div>

      <div className="tabs">
        {['details', 'comments', 'activity'].map((t) => (
          <button key={t} className={tab === t ? 'on' : ''} onClick={() => setTab(t)}>
            {t.charAt(0).toUpperCase() + t.slice(1)}
            {t === 'comments' && bug.comments?.length > 0 && <span className="badge-n" style={{ marginLeft: 6 }}>{bug.comments.length}</span>}
          </button>
        ))}
      </div>

      {tab === 'details' && (
        <div style={{ display: 'grid', gridTemplateColumns: '1fr auto', gap: 18 }}>
          <div>
            <Section label="Description">{bug.description}</Section>
            <Section label="Steps to reproduce" mono>{bug.steps || '—'}</Section>
            <div className="row">
              <Section label="Expected result">{bug.expected || '—'}</Section>
              <Section label="Actual result">{bug.actual || '—'}</Section>
            </div>
            {bug.logs && <Section label="Logs / errors" mono>{bug.logs}</Section>}
            {priority && (
              <div className="reason">
                <b>Why priority {cap(priority.level)}:</b>{' '}
                {priority.reasons.length ? priority.reasons.join('; ') : 'No strong signals — defaults to Low'}
                {' '}(rule score {priority.points}).
              </div>
            )}
            <div style={{ marginTop: 14 }}>
              <div className="sec-label">Evidence</div>
              {(bug.attachments || []).length === 0 && <div style={{ fontSize: 12.5, color: 'var(--faint)' }}>No files attached.</div>}
              <div style={{ display: 'flex', flexWrap: 'wrap', gap: 8 }}>
                {(bug.attachments || []).map((a) => (
                  <AttachmentThumb key={a.id} bugId={bugId} att={a} onOpen={openAttachment} />
                ))}
              </div>
              <div style={{ marginTop: 8 }}>
                <input type="file" multiple accept="image/*,.pdf,.txt,.json,.zip"
                  onChange={(e) => addEvidence(e.target.files)} style={{ fontSize: 12 }} />
              </div>
            </div>
          </div>
          <div style={{ width: 180 }}>
            <MetaRow k="Browser" v={bug.browser || '—'} />
            <MetaRow k="Device" v={bug.device || '—'} />
            <MetaRow k="Severity" v={cap(bug.severity) || '—'} />
            <MetaRow k="Frequency" v={cap(bug.frequency) || '—'} />
            <MetaRow k="Assignee" v={bug.assignee ? bug.assignee.name : 'Unassigned'} />
            <MetaRow k="Updated" v={fmtDate(bug.updatedAt)} />
            <div className="divider" />
            <div style={{ display: 'flex', flexDirection: 'column', alignItems: 'center', gap: 6 }}>
              <QualityRing score={bug.quality} />
              <div style={{ fontSize: 12, fontWeight: 700, color: gradeColor(bug.quality) }}>{grade(bug.quality)} quality</div>
            </div>
            {canManage && (
              <>
                <div className="divider" />
                <div className="field">
                  <label>Update status</label>
                  <select className="sel" value={bug.status} onChange={(e) => setStatus(e.target.value)}>
                    {STATUSES.map((s) => <option key={s.value} value={s.value}>{s.label}</option>)}
                  </select>
                </div>
                {isAdmin && (
                  <div className="field">
                    <label>Assign to developer</label>
                    <select className="sel" value={bug.assignee?.id || ''} onChange={(e) => assign(e.target.value)}>
                      <option value="">Unassigned</option>
                      {developers.map((d) => <option key={d.id} value={d.id}>{d.name}</option>)}
                    </select>
                  </div>
                )}
              </>
            )}
          </div>
        </div>
      )}

      {tab === 'comments' && (
        <div>
          {(bug.comments || []).length === 0 && <div style={{ color: 'var(--faint)', fontSize: 13, marginBottom: 12 }}>No comments yet.</div>}
          {(bug.comments || []).map((c) => (
            <div className="comment" key={c.id}>
              <Avatar user={c.author} size={30} />
              <div className="body">
                <div className="cmeta">{c.author?.name} · {fmtDate(c.createdAt)}</div>
                <div style={{ fontSize: 13 }}>{c.text}</div>
              </div>
            </div>
          ))}
          {canManage ? (
            <div style={{ marginTop: 14, display: 'flex', gap: 9 }}>
              <input className="inp" placeholder="Add a comment…" value={comment}
                onChange={(e) => setComment(e.target.value)}
                onKeyDown={(e) => { if (e.key === 'Enter') addComment() }} />
              <button className="btn pri" onClick={addComment}>Post</button>
            </div>
          ) : (
            <div style={{ fontSize: 12, color: 'var(--faint)', marginTop: 8 }}>Developers and admins can add comments here.</div>
          )}
        </div>
      )}

      {tab === 'activity' && (
        <div>
          {(bug.activities || []).length === 0 && <div style={{ color: 'var(--faint)', fontSize: 13 }}>No activity recorded.</div>}
          {[...(bug.activities || [])].reverse().map((a) => (
            <div key={a.id} style={{ display: 'flex', gap: 10, padding: '9px 0', borderBottom: '1px solid var(--line)' }}>
              <div style={{ width: 8, height: 8, borderRadius: '50%', background: 'var(--accent)', marginTop: 6, flex: '0 0 8px' }} />
              <div>
                <div style={{ fontSize: 13 }}>{a.text}</div>
                <div style={{ fontSize: 11, color: 'var(--faint)' }}>{a.actor?.name} · {fmtDate(a.createdAt)}</div>
              </div>
            </div>
          ))}
        </div>
      )}
    </Modal>
  )
}

function AttachmentThumb({ bugId, att, onOpen }) {
  const [url, setUrl] = useState(null)
  const isImg = (att.contentType || '').startsWith('image/')
  useEffect(() => {
    if (!isImg) return
    let obj
    bugsApi.attachmentBlob(bugId, att.id).then((b) => { obj = URL.createObjectURL(b); setUrl(obj) }).catch(() => {})
    return () => { if (obj) URL.revokeObjectURL(obj) }
  }, [att.id])
  return (
    <div style={{ width: 84 }}>
      {isImg && url ? (
        <img src={url} alt={att.filename} onClick={() => onOpen(att)}
          style={{ width: 84, height: 84, objectFit: 'cover', borderRadius: 8, border: '1px solid var(--line)', cursor: 'pointer' }} />
      ) : (
        <div onClick={() => onOpen(att)} title={att.filename}
          style={{ width: 84, height: 84, borderRadius: 8, border: '1px solid var(--line)', background: 'var(--panel2)', display: 'grid', placeItems: 'center', cursor: 'pointer', fontSize: 11, fontWeight: 700, color: 'var(--muted)' }}>
          {(att.filename.split('.').pop() || 'file').toUpperCase()}
        </div>
      )}
      <div style={{ fontSize: 10.5, color: 'var(--faint)', marginTop: 3, whiteSpace: 'nowrap', overflow: 'hidden', textOverflow: 'ellipsis' }} title={att.filename}>{att.filename}</div>
    </div>
  )
}

function Section({ label, children, mono }) {
  return (
    <div style={{ marginBottom: 14 }}>
      <div className="sec-label">{label}</div>
      <div className={mono ? 'mono' : ''} style={{
        fontSize: mono ? 12 : 13, whiteSpace: 'pre-wrap', lineHeight: 1.6,
        ...(mono ? { background: 'var(--panel2)', border: '1px solid var(--line)', borderRadius: 8, padding: '10px 12px' } : {}),
      }}>{children}</div>
    </div>
  )
}
function MetaRow({ k, v }) {
  return <div className="kv"><span className="k">{k}</span><span className="v">{v}</span></div>
}
function cap(s) { return s ? s.charAt(0) + s.slice(1).toLowerCase() : '' }
function grade(s) { return s >= 85 ? 'Excellent' : s >= 65 ? 'Good' : s >= 45 ? 'Fair' : 'Poor' }
function gradeColor(s) { return s >= 85 ? 'var(--ok)' : s >= 65 ? 'var(--teal)' : s >= 45 ? 'var(--warn)' : 'var(--bad)' }
