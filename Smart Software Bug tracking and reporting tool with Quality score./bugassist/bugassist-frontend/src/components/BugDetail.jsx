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

// The big bug popup, does a load of the requirements at once: Essential 9 (status),
// 10 (comments), 11 (mark duplicate), 12 (the whole triage tab - priority, dup contrast,
// dev suggestions), plus Desirable 2 (activity timeline) and Desirable 4 (the "why" reasons).
export default function BugDetail({ bugId, onClose, onChanged }) {
  const { user } = useAuth()
  const { push } = useToast()
  const [bug, setBug] = useState(null)
  const [triage, setTriage] = useState(null)
  const [developers, setDevelopers] = useState([])
  const [tab, setTab] = useState('details')
  const [comment, setComment] = useState('')
  const [summary, setSummary] = useState(null)
  const [summarising, setSummarising] = useState(false)
  const [qualityInfo, setQualityInfo] = useState(null)

  // Essential 2: work these out up front so I never render a button the backend would 403 on
  const isManager = user.role === 'ADMIN' || user.role === 'PROJECT_MANAGER'  // can assign devs
  const isDev = user.role === 'DEVELOPER' || user.role === 'ADMIN'            // status/comment/related/request-info/external-link
  const isAdmin = user.role === 'ADMIN'                                       // the only one who can mark a duplicate
  const canManage = isManager || isDev                                       // gets to see the triage tab at all

  const load = () => bugsApi.get(bugId).then(setBug).catch((e) => { push(apiError(e), 'bad'); onClose() })

  useEffect(() => { load() }, [bugId])
  useEffect(() => { bugsApi.quality(bugId).then(setQualityInfo).catch(() => {}) }, [bugId])
  useEffect(() => {
    // Essential 12: only load the triage data once they actually open that tab and I don't
    // already have it (refresh() nulls triage so this runs again after a change).
    // if it fails I still set triage to something non-null, otherwise it'd retry forever
    if (tab === 'triage' && canManage && !triage) {
      bugsApi.triage(bugId).then(setTriage).catch((e) => { setTriage({ failed: true }); push(apiError(e), 'bad') })
      if (isManager) usersApi.developers().then(setDevelopers).catch(() => {})
    }
  }, [tab, triage, bugId])

  const refresh = () => { load(); setTriage(null); onChanged && onChanged() }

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
  const markDuplicate = async (originalId) => {
    try { await bugsApi.markDuplicate(bugId, originalId); push('Marked as duplicate', 'info'); refresh() }
    catch (e) { push(apiError(e), 'bad') }
  }
  const markRelated = async (otherId) => {
    try { await bugsApi.markRelated(bugId, otherId); push('Linked as related', 'info'); refresh() }
    catch (e) { push(apiError(e), 'bad') }
  }
  const requestInfo = async () => {
    try { await bugsApi.requestInfo(bugId, ''); push('Requested more information from the reporter', 'info'); refresh() }
    catch (e) { push(apiError(e), 'bad') }
  }
  const linkExternal = async () => {
    const url = window.prompt('Paste the GitHub / GitLab issue URL (leave blank to remove):', bug.externalUrl || '')
    if (url === null) return
    try { await bugsApi.setExternalLink(bugId, url); push(url.trim() ? 'External issue linked' : 'Link removed', 'info'); refresh() }
    catch (e) { push(apiError(e), 'bad') }
  }
  const doSummarise = async () => {
    setSummarising(true)
    try { setSummary(await bugsApi.summary(bugId)) }
    catch (e) { push(apiError(e), 'bad') }
    finally { setSummarising(false) }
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

  // Essential 9: only devs/admins get the status buttons - a PM or reporter just sees Close
  const foot = (
    <>
      <button className="btn" onClick={onClose}>Close</button>
      {isDev && bug.status !== 'RESOLVED' && <button className="btn" onClick={() => setStatus('RESOLVED')}><Icon name="check" size={14} />Mark resolved</button>}
      {isDev && bug.status !== 'IN_PROGRESS' && bug.status !== 'RESOLVED' && <button className="btn pri" onClick={() => setStatus('IN_PROGRESS')}>Start work</button>}
    </>
  )

  return (
    <Modal wide title={`${bug.reference} · ${bug.title}`} icon="bug" onClose={onClose} foot={foot}>
      <div style={{ display: 'flex', gap: 10, flexWrap: 'wrap', marginBottom: 14, alignItems: 'center' }}>
        <PriorityPill priority={bug.priority} />
        <StatusPill status={bug.status} />
        <span className="chip">{bug.category || 'Uncategorised'}</span>
        <span className="chip">{bug.projectKey}</span>
        {bug.externalUrl && (
          <a className="chip" href={bug.externalUrl} target="_blank" rel="noreferrer"
            style={{ color: 'var(--accent)', borderColor: 'var(--accent)' }}>
            <Icon name="link" size={12} />Tracker issue
          </a>
        )}
        <div style={{ marginLeft: 'auto', display: 'flex', alignItems: 'center', gap: 8 }}>
          <Avatar user={bug.reporter} size={22} />
          <span style={{ fontSize: 12, color: 'var(--faint)' }}>reported by {bug.reporter?.name}, {fmtDate(bug.createdAt)}</span>
        </div>
      </div>

      {bug.duplicateOf && (
        <div className="dupwarn" style={{ marginBottom: 14 }}>
          <h4><Icon name="link" size={14} />This is a duplicate</h4>
          <div style={{ fontSize: 12.5 }}>Linked to an existing original report.</div>
        </div>
      )}

      <div className="tabs">
        {['details', 'triage', 'comments', 'activity'].map((t) => (
          <button key={t} className={tab === t ? 'on' : ''} onClick={() => setTab(t)}>
            {t.charAt(0).toUpperCase() + t.slice(1)}
            {t === 'comments' && bug.comments?.length > 0 && <span className="badge-n" style={{ marginLeft: 6 }}>{bug.comments.length}</span>}
          </button>
        ))}
      </div>

      {tab === 'details' && (
        <div style={{ display: 'grid', gridTemplateColumns: '1fr auto', gap: 18 }}>
          <div>
            <div style={{ display: 'flex', alignItems: 'center', gap: 10, marginBottom: 12 }}>
              <button className="btn sm" onClick={doSummarise} disabled={summarising}>
                <Icon name="spark" size={13} />{summarising ? 'Summarising…' : 'Summarise'}
              </button>
              {summary && (
                <span style={{ fontSize: 11, color: 'var(--faint)' }}>
                  {summary.aiGenerated ? 'AI (local Ollama)' : 'rule-based summary'}
                </span>
              )}
            </div>
            {summary && (
              <div className="reason" style={{ marginTop: 0, marginBottom: 14 }}>
                {summary.summary}
              </div>
            )}
            <Section label="Description">{bug.description}</Section>
            <Section label="Steps to reproduce" mono>{bug.steps || '—'}</Section>
            <div className="row">
              <Section label="Expected result">{bug.expected || '—'}</Section>
              <Section label="Actual result">{bug.actual || '—'}</Section>
            </div>
            {bug.logs && <Section label="Logs / errors" mono>{bug.logs}</Section>}
            <div style={{ marginBottom: 14 }}>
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
            {isDev && (
              <button className="btn sm" style={{ width: '100%', marginTop: 8, justifyContent: 'center' }} onClick={linkExternal}>
                <Icon name="link" size={13} />{bug.externalUrl ? 'Edit tracker link' : 'Link GitHub/GitLab'}
              </button>
            )}
            <div className="divider" />
            <div style={{ display: 'flex', flexDirection: 'column', alignItems: 'center', gap: 6 }}>
              <QualityRing score={bug.quality} />
              <div style={{ fontSize: 12, fontWeight: 700, color: gradeColor(bug.quality) }}>{grade(bug.quality)} quality</div>
              {qualityInfo?.ruleset && (
                <span className="chip" title="Rule set matched to the reporter type: general users are judged on the essentials, technical users on the full diagnostic checklist.">
                  {qualityInfo.ruleset === 'GENERAL' ? 'General-user rules' : 'Technical-user rules'}
                </span>
              )}
            </div>
          </div>
        </div>
      )}

      {tab === 'triage' && (
        <div>
          {!canManage && <div style={{ color: 'var(--faint)', fontSize: 13 }}>Triage tools are available to developers and admins.</div>}
          {canManage && !triage && <Spinner />}
          {canManage && triage?.failed && (
            <div style={{ fontSize: 13, color: 'var(--faint)' }}>
              Couldn't load the triage panel.
              <button className="btn sm" style={{ marginLeft: 8 }} onClick={() => setTriage(null)}>Retry</button>
            </div>
          )}
          {canManage && triage && !triage.failed && (
            <>
              <div className="card" style={{ marginBottom: 14 }}>
                <div style={{ display: 'flex', alignItems: 'center', gap: 10, marginBottom: 4, flexWrap: 'wrap' }}>
                  <b style={{ fontSize: 14 }}>Priority</b>
                  <PriorityPill priority={triage.priority.level} />
                  <span style={{ fontSize: 12, color: 'var(--faint)' }}>rule score {triage.priority.points}</span>
                  {triage.deinflation?.inflated && (
                    <span className="pill p-high" title="Reporter severity higher than grounded signals justify">
                      <Icon name="alert" size={12} />Possible over-claim
                    </span>
                  )}
                </div>
                {/* Desirable 4: the "Why:" line - I show the actual rule reasons, not just the number */}
                <div className="reason"><b>Why:</b> {triage.priority.reasons.length ? triage.priority.reasons.join('; ') : 'No strong signals — defaults to Low'}.</div>
                {triage.deinflation && (
                  <div className="reason" style={{ marginTop: 8 }}>
                    <b>Severity vs priority:</b> reporter marked <b>{triage.deinflation.reporterSeverity || '—'}</b> (implies {cap(triage.deinflation.reporterImplied)});
                    grounded priority is <b>{cap(triage.deinflation.groundedPriority)}</b>. {triage.deinflation.note}
                  </div>
                )}
              </div>

              {isManager && (
              <div className="card" style={{ marginBottom: 14 }}>
                <div style={{ display: 'flex', alignItems: 'center', gap: 8, flexWrap: 'wrap' }}>
                  <b style={{ fontSize: 14 }}>Suggested developers</b>
                  {triage.routing && (
                    <span className={'pill ' + (triage.routing.routeToTriage ? 'p-high' : 's-resolved')}>
                      {triage.routing.routeToTriage ? 'Route to triage' : 'Confident match'}
                    </span>
                  )}
                </div>
                <div style={{ fontSize: 12, color: 'var(--faint)', margin: '4px 0 10px' }}>
                  {triage.routing?.reason || 'Ranked by skill match, category and current workload.'}
                </div>
                {triage.suggestions.slice(0, 3).map((s, i) => (
                  <div key={s.developer.id} style={{ display: 'flex', alignItems: 'center', gap: 10, padding: '8px 0', borderBottom: i < 2 ? '1px solid var(--line)' : 'none' }}>
                    <Avatar user={s.developer} size={30} />
                    <div style={{ flex: 1 }}>
                      <div style={{ fontSize: 13, fontWeight: 600 }}>
                        {s.developer.name}
                        {i === 0 && s.skillMatch && <span className="chip" style={{ marginLeft: 8, fontSize: 10, color: 'var(--teal)', borderColor: 'var(--teal)' }}>Best match</span>}
                      </div>
                      <div style={{ fontSize: 11, color: 'var(--faint)' }}>{s.reasons.join(' · ')} · {s.confidence}% confidence</div>
                    </div>
                    <div style={{ fontSize: 13, fontWeight: 800, color: 'var(--accent)', width: 34, textAlign: 'right' }}>{s.score}</div>
                    {isManager && (bug.assignee?.id === s.developer.id
                      ? <span className="chip" style={{ fontSize: 11, color: 'var(--ok)', borderColor: 'var(--ok)' }}>Assigned</span>
                      : <button className="btn sm" onClick={() => assign(s.developer.id)}>Assign</button>)}
                  </div>
                ))}
              </div>
              )}

              {/* Essential 11/12 + Desirable 4: not just a similarity score - a why-same /
                  why-different breakdown and a recommendation for each suspected duplicate */}
              <div className="card">
                <b style={{ fontSize: 14 }}>Contrastive duplicate triage</b>
                <div style={{ fontSize: 12, color: 'var(--faint)', margin: '4px 0 6px' }}>
                  TF-IDF similarity, then a why-same / why-different breakdown and a recommendation — not just a score.
                </div>
                {(!triage.contrasts || triage.contrasts.length === 0) &&
                  <div style={{ fontSize: 12.5, color: 'var(--muted)' }}>No likely duplicates found.</div>}
                {(triage.contrasts || []).map((c) => (
                  <div className="contrast" key={c.other.id}>
                    <div className="chead">
                      <span className="title">{c.other.title}</span>
                      <span style={{ fontSize: 11, color: 'var(--faint)' }}>{c.other.reference}</span>
                      <span style={{ marginLeft: 'auto', fontSize: 12, fontWeight: 800, color: 'var(--accent)' }}>{c.similarity}%</span>
                    </div>
                    <div className="split2">
                      <div className="why same">
                        <h5><Icon name="check" size={12} />Why they may be the same</h5>
                        <ul>{c.whySame.map((w, k) => <li key={k}>{w}</li>)}</ul>
                      </div>
                      <div className="why diff">
                        <h5><Icon name="x" size={12} />Why they may differ</h5>
                        <ul>{c.whyDifferent.map((w, k) => <li key={k}>{w}</li>)}</ul>
                      </div>
                    </div>
                    <div className="fdiff">
                      {c.fields.map((fd) => (
                        <div className="frow" key={fd.label}>
                          <span className="fk">{fd.label}</span>
                          <span className="fv"><span className="same-dot" style={{ background: fd.same ? 'var(--ok)' : 'var(--warn)' }} />{fd.valueThis}</span>
                          <span className="fv">{fd.valueOther}</span>
                        </div>
                      ))}
                    </div>
                    <div className="rec">
                      <span className={'rec-badge rec-' + c.recommendation.toLowerCase()}>{RECO_LABEL[c.recommendation] || c.recommendation}</span>
                      <span style={{ fontSize: 12.5, color: 'var(--muted)' }}>{c.recommendationReason} <b style={{ color: 'var(--ink)' }}>({c.confidence}% confidence)</b></span>
                    </div>
                    {isDev && bug.status !== 'DUPLICATE' && (
                      <div className="rec-actions">
                        {isAdmin && <button className="btn sm" onClick={() => markDuplicate(c.other.id)}>Mark as duplicate</button>}
                        <button className="btn sm" onClick={() => markRelated(c.other.id)}>Link as related</button>
                        <button className="btn sm" onClick={requestInfo}>Request more info</button>
                      </div>
                    )}
                  </div>
                ))}
              </div>

              <div className="divider" />
              <div className="row">
                {isDev && (
                  <div className="field">
                    <label>Update status</label>
                    <select className="sel" value={bug.status} onChange={(e) => setStatus(e.target.value)}>
                      {STATUSES.map((s) => <option key={s.value} value={s.value}>{s.label}</option>)}
                    </select>
                  </div>
                )}
                {isManager && (
                  <div className="field">
                    <label>Assign to developer</label>
                    <select className="sel" value={bug.assignee?.id || ''} onChange={(e) => assign(e.target.value)}>
                      <option value="">Unassigned</option>
                      {developers.map((d) => <option key={d.id} value={d.id}>{d.name}</option>)}
                    </select>
                  </div>
                )}
              </div>
            </>
          )}
        </div>
      )}

      {/* Essential 10: comments thread */}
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
          {isDev ? (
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
        <ActivityTimeline bug={bug} />
      )}
    </Modal>
  )
}

// Desirable 2: pick an icon/colour for a timeline row by sniffing keywords in its text
function activityStyle(text) {
  const t = (text || '').toLowerCase()
  if (t.includes('report') || t.includes('created') || t.includes('submitted')) return { icon: 'plus', color: 'var(--ok)' }
  if (t.includes('assign')) return { icon: 'users', color: 'var(--violet)' }
  if (t.includes('resolv') || t.includes('closed') || t.includes('fixed')) return { icon: 'bug', color: 'var(--ok)' }
  if (t.includes('reopen')) return { icon: 'alert', color: 'var(--amber)' }
  if (t.includes('priority') || t.includes('severity') || t.includes('triage')) return { icon: 'chart', color: 'var(--accent)' }
  if (t.includes('status')) return { icon: 'dash', color: 'var(--accent)' }
  if (t.includes('comment')) return { icon: 'comment', color: 'var(--muted)' }
  return { icon: 'bug', color: 'var(--amber)' }
}

function relTime(iso) {
  if (!iso) return ''
  const then = new Date(iso).getTime()
  const s = Math.round((Date.now() - then) / 1000)
  if (s < 60) return 'just now'
  const m = Math.round(s / 60); if (m < 60) return `${m}m ago`
  const h = Math.round(m / 60); if (h < 24) return `${h}h ago`
  const d = Math.round(h / 24); if (d < 30) return `${d}d ago`
  return fmtDate(iso)
}

function dayKey(iso) {
  const d = new Date(iso)
  return d.toLocaleDateString(undefined, { weekday: 'long', day: 'numeric', month: 'long', year: 'numeric' })
}

// Desirable 2: the activity history timeline on the bug
function ActivityTimeline({ bug }) {
  const acts = [...(bug.activities || [])].sort((a, b) => new Date(b.createdAt) - new Date(a.createdAt))
  if (acts.length === 0) return <div style={{ color: 'var(--faint)', fontSize: 13 }}>No activity recorded yet.</div>

  // group the events by day, newest day at the top
  const groups = []
  for (const a of acts) {
    const k = dayKey(a.createdAt)
    let g = groups.find((x) => x.k === k)
    if (!g) { g = { k, items: [] }; groups.push(g) }
    g.items.push(a)
  }

  return (
    <div>
      <div style={{ fontSize: 12.5, color: 'var(--faint)', marginBottom: 14 }}>
        {acts.length} event{acts.length === 1 ? '' : 's'} · reported by <b style={{ color: 'var(--muted)' }}>{bug.reporter?.name || 'unknown'}</b> {relTime(bug.createdAt)}
      </div>
      {groups.map((g) => (
        <div key={g.k} style={{ marginBottom: 18 }}>
          <div className="sec-label" style={{ marginBottom: 10 }}>{g.k}</div>
          <div style={{ position: 'relative', paddingLeft: 26 }}>
            {/* the vertical line running through the timeline dots */}
            <div style={{ position: 'absolute', left: 11, top: 4, bottom: 4, width: 2, background: 'var(--line)' }} />
            {g.items.map((a) => {
              const st = activityStyle(a.text)
              return (
                <div key={a.id} style={{ position: 'relative', paddingBottom: 16 }}>
                  <div style={{
                    position: 'absolute', left: -26, top: 0, width: 24, height: 24, borderRadius: '50%',
                    background: 'var(--panel)', border: `2px solid ${st.color}`, color: st.color,
                    display: 'grid', placeItems: 'center',
                  }}>
                    <Icon name={st.icon} size={12} />
                  </div>
                  <div style={{ fontSize: 13, lineHeight: 1.45 }}>{a.text}</div>
                  <div style={{ display: 'flex', alignItems: 'center', gap: 7, marginTop: 4 }}>
                    {a.actor && <Avatar user={a.actor} size={18} />}
                    <span style={{ fontSize: 11.5, color: 'var(--faint)' }}>
                      {a.actor?.name || 'System'} · {relTime(a.createdAt)}
                    </span>
                  </div>
                </div>
              )
            })}
          </div>
        </div>
      ))}
    </div>
  )
}

// Essential 5: little thumbnail for one piece of evidence - shows the image if it is one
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
        ...(mono ? { background: 'var(--bg)', border: '1px solid var(--line)', borderRadius: 8, padding: '10px 12px' } : {}),
      }}>{children}</div>
    </div>
  )
}
function MetaRow({ k, v }) {
  return <div className="kv"><span className="k">{k}</span><span className="v">{v}</span></div>
}
const RECO_LABEL = {
  DUPLICATE: 'Likely duplicate',
  RELATED: 'Related, not same',
  SEPARATE: 'Separate bugs',
  NEEDS_INFO: 'Needs more info',
}
function cap(s) { return s ? s.charAt(0) + s.slice(1).toLowerCase() : '' }
function grade(s) { return s >= 85 ? 'Excellent' : s >= 65 ? 'Good' : s >= 45 ? 'Fair' : 'Poor' }
function gradeColor(s) { return s >= 85 ? 'var(--ok)' : s >= 65 ? 'var(--teal)' : s >= 45 ? 'var(--warn)' : 'var(--bad)' }
