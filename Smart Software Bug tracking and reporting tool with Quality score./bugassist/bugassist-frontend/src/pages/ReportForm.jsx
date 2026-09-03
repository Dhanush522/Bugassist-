import { useState, useEffect, useRef, useMemo } from 'react'
import { useNavigate } from 'react-router-dom'
import { bugsApi } from '../api/bugs'
import { projectsApi } from '../api/projects'
import { assistantApi } from '../api/assistant'
import { apiError } from '../api/client'
import { useToast } from '../context/ToastContext'
import { Modal } from '../components/Modal'
import { Icon, QualityRing } from '../components/ui'
import { CATEGORIES, BROWSERS, DEVICES, SEVERITIES, FREQUENCIES } from '../constants'

// The report form - probably the heart of the whole project. Essential 5 (the structured
// form + evidence), 6 (missing-info dialog), 7 (the live quality score + checklist on the
// right), plus Desirable 1 (the AI guided report) and my Extra bits - the gibberish warning
// and the general-vs-technical modes that change which fields are asked for.

const BLANK = {
  projectId: '', title: '', description: '', steps: '', expected: '', actual: '',
  browser: '', device: '', category: '', severity: '', frequency: '', logs: '',
}

const REQUIRED_TECH = ['title', 'description', 'steps', 'expected', 'actual', 'category']
const REQUIRED_GEN = ['title', 'description']

// Essential 7: waits for typing to stop before updating, so I'm not hitting the
// quality/duplicate endpoints on literally every keystroke
function useDebounced(value, delay = 450) {
  const [v, setV] = useState(value)
  useEffect(() => {
    const t = setTimeout(() => setV(value), delay)
    return () => clearTimeout(t)
  }, [value, delay])
  return v
}

export default function ReportForm() {
  const navigate = useNavigate()
  const { push } = useToast()
  const [projects, setProjects] = useState([])
  const [mode, setMode] = useState('TECHNICAL')
  const [f, setF] = useState(BLANK)
  const [touched, setTouched] = useState({})
  const [missing, setMissing] = useState(null)
  const [quality, setQuality] = useState({ score: 0, grade: 'Poor', earned: 0, max: 100, ruleset: 'TECHNICAL', rules: [] })
  const [dups, setDups] = useState([])
  const [busy, setBusy] = useState(false)
  const [files, setFiles] = useState([])
  const [interview, setInterview] = useState(null)  // Essential 6: bug + category + follow-up questions/answers for the missing-info modal
  const [guided, setGuided] = useState(false)       // Desirable 1: opens the AI chat-style guided form for non-technical reporters

  const tech = mode === 'TECHNICAL'
  const REQUIRED = tech ? REQUIRED_TECH : REQUIRED_GEN

  useEffect(() => {
    projectsApi.list().then((ps) => {
      setProjects(ps)
      if (ps.length) setF((s) => ({ ...s, projectId: ps[0].id }))
    }).catch((e) => push(apiError(e), 'bad'))
  }, [])

  const set = (k, v) => setF((s) => ({ ...s, [k]: v }))
  const mark = (k) => setTouched((t) => ({ ...t, [k]: true }))

  // Essential 5: make one object-url per picked file for the thumbnails, and revoke them when
  // the selection changes / on unmount - fixed the leak I had from calling createObjectURL in render
  const previews = useMemo(
    () => files.map((file) => ({ name: file.name, type: file.type, url: URL.createObjectURL(file) })),
    [files]
  )
  useEffect(() => () => previews.forEach((p) => URL.revokeObjectURL(p.url)), [previews])

  // Essential 7/12: refresh the quality checklist + duplicate list as they type, but debounced so I'm not spamming the backend
  const debounced = useDebounced(f, 500)
  useEffect(() => {
    if (!debounced.projectId) return
    // send reportMode along too, so the live checklist matches whichever rule set
    // (GENERAL/TECHNICAL) the bug will actually be graded against when it's submitted
    bugsApi.previewQuality({ ...debounced, reportMode: mode, hasEvidence: files.length > 0 }).then(setQuality).catch(() => {})
    if ((debounced.title || '').length > 5 || (debounced.description || '').length > 20) {
      bugsApi.previewDuplicates(debounced).then(setDups).catch(() => {})
    } else {
      setDups([])
    }
  }, [debounced, mode, files.length])

  const localMissing = REQUIRED.filter((k) => !(f[k] || '').toString().trim())
  const err = (k) => touched[k] && localMissing.includes(k)
  const isReq = (k) => REQUIRED.includes(k)

  // Essential 5/6: try to submit - if required fields are blank, pop the missing-info modal instead
  const submit = async () => {
    if (localMissing.length) {
      const t = {}; REQUIRED.forEach((k) => (t[k] = true)); setTouched(t)
      setMissing({
        missingRequired: localMissing.map((k) => ({ key: k, label: labelFor(k) })),
        missingRecommended: recommendedMissing(f, tech),
      })
      return
    }
    setBusy(true)
    try {
      const bug = await bugsApi.create({ ...f, reportMode: mode })
      // Essential 5: evidence uploads happen one by one once the bug exists - each one nudges the quality score up
      let created = bug
      for (const file of files) {
        try { created = await bugsApi.uploadAttachment(bug.id, file) }
        catch (e) { push(`Could not upload ${file.name}: ${apiError(e)}`, 'bad') }
      }
      // Essential 6: if the backend has category-specific follow-ups for this bug, ask them now
      let questions = []
      try { questions = (await bugsApi.interview(bug.id)).questions || [] } catch { /* no big deal if this fails, the bug's already saved */ }
      if (questions.length) {
        setInterview({ bug: created, category: questions[0].category, questions, answers: {} })
      } else {
        push(`Bug submitted — quality ${created.quality}/100, priority ${cap(created.priority)}`, 'ok')
        navigate('/bugs')
      }
    } catch (e) {
      if (e?.response?.status === 422 && e.response.data?.missingRequired) {
        setMissing(e.response.data)
      } else {
        push(apiError(e), 'bad')
      }
    } finally {
      setBusy(false)
    }
  }

  return (
    <div style={{ display: 'grid', gridTemplateColumns: '1fr 320px', gap: 20, alignItems: 'start' }}>
      <div className="card">
        <h3 style={{ fontSize: 16, marginBottom: 4 }}>Structured bug report</h3>
        <p style={{ color: 'var(--faint)', fontSize: 12.5, marginBottom: 14 }}>
          The more complete your report, the higher its quality score and the faster it gets fixed.
          Fields marked <span style={{ color: 'var(--rose)' }}>*</span> are required.
        </p>

        {/* Extra: general vs technical toggle - flips which fields below are required */}
        <div className="field">
          <label>Who is reporting?</label>
          <div className="seg" style={{ maxWidth: 360 }}>
            <button className={!tech ? 'on' : ''} onClick={() => setMode('GENERAL')} type="button">General user</button>
            <button className={tech ? 'on' : ''} onClick={() => setMode('TECHNICAL')} type="button">Technical user</button>
          </div>
          <div className="hint">
            {tech
              ? 'Full technical detail (steps, expected/actual, logs) is requested up front.'
              : 'A simplified form — just the essentials. Or let the AI interview you and draft it for you.'}
          </div>
          {!tech && (
            <button className="btn" style={{ marginTop: 10 }} onClick={() => setGuided(true)} type="button">
              <Icon name="chat" size={15} />Build it for me — AI guided report
            </button>
          )}
        </div>

        <div className="field">
          <label>Project {isReq('projectId') && <span className="req">*</span>}</label>
          <select className="sel" value={f.projectId} onChange={(e) => set('projectId', e.target.value)}>
            {projects.map((p) => <option key={p.id} value={p.id}>{p.projectKey} — {p.name}</option>)}
          </select>
        </div>

        <div className="field">
          <label>Title {isReq('title') && <span className="req">*</span>}</label>
          <input className={'inp' + (err('title') ? ' err' : '')} value={f.title}
            onBlur={() => mark('title')} onChange={(e) => set('title', e.target.value)}
            placeholder="Short summary, e.g. 'Checkout fails with 500 on card payment'" />
        </div>

        {/* Essential 12: heads-up about existing reports that look similar, shown live as they type */}
        {dups.length > 0 && (
          <div className="dupwarn">
            <h4><Icon name="alert" size={15} />Possible duplicate{dups.length > 1 ? 's' : ''} found</h4>
            <div style={{ fontSize: 12, color: 'var(--muted)', marginBottom: 8 }}>
              These existing reports look similar (TF-IDF text similarity). You can still submit — this is only a suggestion.
            </div>
            {dups.map((d) => (
              <div className="dup" key={d.bug.id}>
                <span style={{ flex: 1, fontWeight: 600 }}>{d.bug.title}</span>
                <div className="sim-bar"><span style={{ width: d.similarity + '%' }} /></div>
                <span style={{ fontSize: 11, color: 'var(--faint)', width: 34, textAlign: 'right' }}>{d.similarity}%</span>
              </div>
            ))}
          </div>
        )}

        <div className="field">
          <label>Description {isReq('description') && <span className="req">*</span>}</label>
          <textarea className={'ta' + (err('description') ? ' err' : '')} value={f.description}
            onBlur={() => mark('description')} onChange={(e) => set('description', e.target.value)}
            placeholder="Describe the problem and its impact. What breaks, and who does it affect?" />
          {/* Extra: gibberish warning if the description looks like keyboard-mash */}
          {looksGibberish(f.description) && (
            <div className="warn-box" style={{ marginTop: 8 }}>
              <h4><Icon name="alert" size={15} />This doesn’t look like readable text</h4>
              <div style={{ fontSize: 12.5, color: 'var(--muted)' }}>
                Please describe the problem in plain words — a developer needs to understand and reproduce it.
                You can still submit, but reports that look like random or placeholder text are flagged, and
                repeatedly sending them will get your account blocked and reported to an admin.
              </div>
            </div>
          )}
        </div>

        {tech && (
          <div className="field">
            <label>Steps to reproduce {isReq('steps') && <span className="req">*</span>}</label>
            <textarea className={'ta' + (err('steps') ? ' err' : '')} value={f.steps}
              onBlur={() => mark('steps')} onChange={(e) => set('steps', e.target.value)}
              placeholder={'One step per line:\n1. Login as a user\n2. Open checkout\n3. Click Pay\n4. See error'} />
            <div className="hint">List each action on its own line so a developer can follow them exactly.</div>
          </div>
        )}

        {tech && (
          <div className="row">
            <div className="field">
              <label>Expected result {isReq('expected') && <span className="req">*</span>}</label>
              <textarea className={'ta' + (err('expected') ? ' err' : '')} style={{ minHeight: 64 }}
                value={f.expected} onBlur={() => mark('expected')} onChange={(e) => set('expected', e.target.value)}
                placeholder="What should happen if it worked?" />
            </div>
            <div className="field">
              <label>Actual result {isReq('actual') && <span className="req">*</span>}</label>
              <textarea className={'ta' + (err('actual') ? ' err' : '')} style={{ minHeight: 64 }}
                value={f.actual} onBlur={() => mark('actual')} onChange={(e) => set('actual', e.target.value)}
                placeholder="What actually happened?" />
            </div>
          </div>
        )}

        {tech && (
        <div className="row3">
          <div className="field">
            <label>Category {isReq('category') && <span className="req">*</span>}</label>
            <select className={'sel' + (err('category') ? ' err' : '')} value={f.category}
              onBlur={() => mark('category')} onChange={(e) => set('category', e.target.value)}>
              <option value="">Select…</option>
              {CATEGORIES.map((c) => <option key={c}>{c}</option>)}
            </select>
          </div>
          <div className="field">
            <label>Severity <span style={{ color: 'var(--faint)', fontWeight: 500 }}>(your impact)</span></label>
            <select className="sel" value={f.severity} onChange={(e) => set('severity', e.target.value)}>
              <option value="">Select…</option>
              {SEVERITIES.map((s) => <option key={s.value} value={s.value}>{s.label}</option>)}
            </select>
          </div>
          <div className="field">
            <label>Frequency</label>
            <select className="sel" value={f.frequency} onChange={(e) => set('frequency', e.target.value)}>
              <option value="">Select…</option>
              {FREQUENCIES.map((s) => <option key={s.value} value={s.value}>{s.label}</option>)}
            </select>
          </div>
        </div>
        )}

        {tech && (
          <div className="row">
            <div className="field">
              <label>Browser</label>
              <select className="sel" value={f.browser} onChange={(e) => set('browser', e.target.value)}>
                <option value="">Select…</option>
                {BROWSERS.map((c) => <option key={c}>{c}</option>)}
              </select>
            </div>
            <div className="field">
              <label>Device type</label>
              <select className="sel" value={f.device} onChange={(e) => set('device', e.target.value)}>
                <option value="">Select…</option>
                {DEVICES.map((c) => <option key={c}>{c}</option>)}
              </select>
            </div>
          </div>
        )}

        {tech && (
          <div className="field">
            <label>Logs / error messages</label>
            <textarea className="ta mono" style={{ minHeight: 64, fontSize: 12 }} value={f.logs}
              onChange={(e) => set('logs', e.target.value)}
              placeholder="Paste any console output, stack trace or error text." />
          </div>
        )}

        <div className="field">
          <label>Screenshot / file evidence</label>
          <input type="file" multiple accept="image/*,.pdf,.txt,.json,.zip"
            onChange={(e) => setFiles(Array.from(e.target.files))}
            style={{ fontSize: 13 }} />
          <div className="hint">
            {files.length > 0
              ? `${files.length} file(s) ready — attached when you submit (adds to your quality score).`
              : 'Images, PDF, text, JSON or zip up to 5 MB each. Optional but improves the report.'}
          </div>
          {files.length > 0 && (
            <div style={{ display: 'flex', flexWrap: 'wrap', gap: 8, marginTop: 10 }}>
              {previews.map((p, i) => (
                <div key={i} style={{ position: 'relative', width: 72 }}>
                  {p.type.startsWith('image/') ? (
                    <img src={p.url} alt={p.name}
                      style={{ width: 72, height: 72, objectFit: 'cover', borderRadius: 8, border: '1px solid var(--line)' }} />
                  ) : (
                    <div style={{ width: 72, height: 72, borderRadius: 8, border: '1px solid var(--line)', display: 'grid', placeItems: 'center', background: 'var(--panel2)', fontSize: 10, color: 'var(--faint)', textAlign: 'center', padding: 4, overflow: 'hidden' }}>
                      {p.name.split('.').pop().toUpperCase()}
                    </div>
                  )}
                  <div style={{ fontSize: 10, color: 'var(--faint)', marginTop: 3, whiteSpace: 'nowrap', overflow: 'hidden', textOverflow: 'ellipsis' }}>{p.name}</div>
                  <button type="button" onClick={() => setFiles((fs) => fs.filter((_, k) => k !== i))}
                    style={{ position: 'absolute', top: -6, right: -6, width: 18, height: 18, borderRadius: '50%', background: 'var(--bad)', color: '#fff', fontSize: 12, lineHeight: 1, display: 'grid', placeItems: 'center' }} title="Remove">×</button>
                </div>
              ))}
            </div>
          )}
        </div>

        <div className="divider" />
        <div style={{ display: 'flex', gap: 10, justifyContent: 'flex-end' }}>
          <button className="btn ghost" onClick={() => { setF({ ...BLANK, projectId: projects[0]?.id || '' }); setTouched({}); setFiles([]) }}>Clear</button>
          <button className="btn pri" onClick={submit} disabled={busy}>
            <Icon name="check" size={15} />{busy ? 'Submitting…' : 'Submit report'}
          </button>
        </div>
      </div>

      {/* Essential 7: sticky sidebar - the quality ring + checklist that update live as they fill the form */}
      <div style={{ display: 'flex', flexDirection: 'column', gap: 16, position: 'sticky', top: 90 }}>
        <div className="card">
          <div style={{ display: 'flex', alignItems: 'center', gap: 14 }}>
            <QualityRing score={quality.score} />
            <div>
              <div style={{ fontSize: 12, color: 'var(--faint)' }}>Report quality</div>
              <div style={{ fontSize: 18, fontWeight: 800, color: gradeColor(quality.score) }}>{quality.grade}</div>
              <div style={{ fontSize: 11, color: 'var(--faint)' }}>{quality.earned}/{quality.max} points</div>
            </div>
          </div>
          <div style={{ marginTop: 10 }}>
            <span className="chip" title="Reports are scored with a rule set matched to the reporter type — general users are judged on the essentials, technical users on the full diagnostic checklist.">
              {rulesetLabel(quality.ruleset)}
            </span>
          </div>
          <div className="divider" />
          <div className="sec-label">Checklist</div>
          <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
            {quality.rules.map((r) => (
              <div key={r.key} style={{ display: 'flex', alignItems: 'center', gap: 8, fontSize: 12, color: r.passed ? 'var(--ink)' : 'var(--faint)' }}>
                <span style={{ color: r.passed ? 'var(--ok)' : 'var(--faint)', display: 'grid', placeItems: 'center', width: 16 }}>
                  <Icon name={r.passed ? 'check' : 'x'} size={13} />
                </span>
                {r.label}
                <span style={{ marginLeft: 'auto', fontSize: 11, color: 'var(--faint)' }}>+{r.points}</span>
              </div>
            ))}
          </div>
          {/* Essential 7: picked files feed the preview via hasEvidence, so the checklist ticks straight away */}
          {files.length > 0 && (
            <div style={{ marginTop: 10, fontSize: 11.5, color: 'var(--faint)', display: 'flex', gap: 6, alignItems: 'flex-start' }}>
              <span style={{ color: 'var(--teal)', display: 'grid', placeItems: 'center', width: 14, flexShrink: 0, marginTop: 1 }}>
                <Icon name="spark" size={12} />
              </span>
              <span>{files.length} file(s) selected — counted in your quality score.</span>
            </div>
          )}
        </div>
        <div className="card">
          <div className="reason" style={{ marginTop: 0 }}>
            Quality, priority and duplicates are computed by transparent backend rules and NLP — nothing is a black box.
          </div>
        </div>
      </div>

      {/* Essential 6: the missing-info dialog - lists what's required and nudges the recommended extras */}
      {missing && (
        <Modal title="Missing required information" icon="alert" onClose={() => setMissing(null)}
          foot={<button className="btn ghost" onClick={() => setMissing(null)}>Go back and fill</button>}>
          <div className="warn-box">
            <h4><Icon name="alert" size={16} />Please complete these fields before submitting</h4>
            <ul>{missing.missingRequired.map((m) => <li key={m.key}>{m.label}</li>)}</ul>
          </div>
          {missing.missingRecommended?.length > 0 && (
            <div className="tip-box" style={{ marginTop: 14 }}>
              <h4><Icon name="lightbulb" size={14} />Recommended (optional, but improves the report)</h4>
              <div style={{ fontSize: 12.5, color: 'var(--muted)' }}>
                {missing.missingRecommended.map((m) => m.label).join(', ')}
              </div>
            </div>
          )}
        </Modal>
      )}

      {/* Desirable 1: AI guided report - when it's done it drops a draft into the form fields below */}
      {guided && (
        <GuidedReportModal
          onClose={() => setGuided(false)}
          onDraft={(draft) => {
            const inList = (v, list) => (list.includes(v) ? v : '')
            const sevVals = SEVERITIES.map((x) => x.value)
            const freqVals = FREQUENCIES.map((x) => x.value)
            setF((s) => ({
              ...s,
              title: draft.title || s.title,
              description: draft.description || s.description,
              steps: draft.steps || s.steps,
              expected: draft.expected || s.expected,
              actual: draft.actual || s.actual,
              category: CATEGORIES.includes(draft.category) ? draft.category : s.category,
              browser: inList(draft.browser, BROWSERS) || s.browser,
              device: inList(draft.device, DEVICES) || s.device,
              severity: sevVals.includes(draft.severity) ? draft.severity : s.severity,
              frequency: freqVals.includes(draft.frequency) ? draft.frequency : s.frequency,
            }))
            setGuided(false)
            if (String(draft.hasScreenshot) === 'true') {
              push('Draft filled in below — you mentioned a screenshot, so attach it in the Evidence field before submitting.', 'ok')
            } else {
              push('Draft filled in below — review it, then submit.', 'ok')
            }
          }}
        />
      )}

      {interview && (
        <InterviewModal
          data={interview}
          onDone={(res) => {
            setInterview(null)
            if (res) push(<span className="gain"><Icon name="check" size={14} />Report saved — quality {res.qualityBefore} → {res.qualityAfter}</span>, 'ok')
            else push('Report submitted.', 'ok')
            navigate('/bugs')
          }}
        />
      )}
    </div>
  )
}

// Essential 6: pops up right after submit if the backend had follow-up questions for this category
function InterviewModal({ data, onDone }) {
  const { push } = useToast()
  const [answers, setAnswers] = useState({})
  const [busy, setBusy] = useState(false)

  const submit = async () => {
    setBusy(true)
    try {
      const payload = data.questions
        .map((q) => ({ topic: q.topic, question: q.question, answer: (answers[q.topic] || '').trim() }))
        .filter((a) => a.answer)
      const res = await bugsApi.submitInterview(data.bug.id, payload)
      onDone(res)
    } catch (e) {
      push(apiError(e), 'bad'); setBusy(false)
    }
  }

  return (
    <Modal title="A few quick follow-up questions" icon="chat" onClose={() => onDone(null)}
      foot={<>
        <button className="btn ghost" onClick={() => onDone(null)}>Skip</button>
        <button className="btn pri" onClick={submit} disabled={busy}>{busy ? 'Saving…' : 'Add answers'}</button>
      </>}>
      <div className="iv-intro">
        Your report looks like a <b>{data.category}</b> issue. These are the details a developer would
        most likely need to reproduce it — answering even a couple raises your report’s quality.
        You can skip any you’re unsure about.
      </div>
      {data.questions.map((q) => (
        <div className="iv-q" key={q.topic}>
          <label>{q.question}</label>
          <textarea className="ta" style={{ minHeight: 56 }}
            value={answers[q.topic] || ''}
            onChange={(e) => setAnswers((s) => ({ ...s, [q.topic]: e.target.value }))}
            placeholder="Your answer (optional)…" />
        </div>
      ))}
    </Modal>
  )
}

// Desirable 1: chat-style flow for general users - the AI asks questions then drafts the form fields from the answers
function GuidedReportModal({ onClose, onDraft }) {
  const [msgs, setMsgs] = useState([])       // list of { role, content } chat messages, oldest first
  const [input, setInput] = useState('')
  const [busy, setBusy] = useState(false)
  const [aiOff, setAiOff] = useState(false)
  const logRef = useRef()

  const turn = async (history) => {
    setBusy(true)
    try {
      const r = await assistantApi.reportInterview(history.filter((m) => m.role === 'user' || m.role === 'assistant'))
      if (r.aiAvailable === false) setAiOff(true)
      if (r.ready && r.draft) { onDraft(r.draft); return }
      setMsgs((m) => [...m, { role: 'assistant', content: r.question }])
    } catch (e) {
      setMsgs((m) => [...m, { role: 'assistant', content: 'Sorry, something went wrong. You can fill the form manually.' }])
    } finally { setBusy(false) }
  }

  useEffect(() => { turn([]) }, [])   // fire the assistant's first question the moment the modal opens
  useEffect(() => { if (logRef.current) logRef.current.scrollTop = logRef.current.scrollHeight }, [msgs, busy])

  const send = () => {
    const t = input.trim()
    if (!t || busy) return
    setInput('')
    const next = [...msgs, { role: 'user', content: t }]
    setMsgs(next)
    turn(next)
  }

  return (
    <Modal title="Guided report (AI)" icon="chat" onClose={onClose}
      foot={<button className="btn" onClick={onClose}>Cancel</button>}>
      {aiOff && (
        <div className="warn-box" style={{ marginBottom: 12 }}>
          <h4><Icon name="alert" size={15} />AI model not enabled</h4>
          <div style={{ fontSize: 12.5, color: 'var(--muted)' }}>
            The guided interview needs the AI on (install Ollama and enable it, or add Grok credit).
            You can still fill the form manually.
          </div>
        </div>
      )}
      <div className="chat-log" ref={logRef} style={{ maxHeight: 320, border: '1px solid var(--line)', borderRadius: 10, padding: 12 }}>
        {msgs.map((m, i) => <div key={i} className={'msg ' + (m.role === 'assistant' ? 'bot' : 'me')}>{m.content}</div>)}
        {busy && <div className="msg bot">…</div>}
      </div>
      {!aiOff && (
        <div style={{ display: 'flex', gap: 8, marginTop: 12 }}>
          <input className="inp" placeholder="Your answer…" value={input}
            onChange={(e) => setInput(e.target.value)}
            onKeyDown={(e) => { if (e.key === 'Enter') send() }} />
          <button className="btn pri" onClick={send} disabled={busy || !input.trim()}>Send</button>
        </div>
      )}
      <div style={{ fontSize: 11.5, color: 'var(--faint)', marginTop: 8 }}>
        When the assistant has enough, it drafts the report and fills the form for you to review before submitting.
      </div>
    </Modal>
  )
}

function labelFor(k) {
  return { title: 'Title', description: 'Description', steps: 'Steps to reproduce', expected: 'Expected result', actual: 'Actual result', category: 'Category' }[k] || k
}
function recommendedMissing(f, tech) {
  const out = []
  if (!tech) {
    if (!(f.steps || '').trim()) out.push({ key: 'steps', label: 'Steps to reproduce' })
    if (!(f.expected || '').trim()) out.push({ key: 'expected', label: 'Expected result' })
    if (!(f.actual || '').trim()) out.push({ key: 'actual', label: 'Actual result' })
  }
  if (!f.browser) out.push({ key: 'browser', label: 'Browser' })
  if (!f.device) out.push({ key: 'device', label: 'Device type' })
  if (!(f.logs || '').trim()) out.push({ key: 'logs', label: 'Logs / error messages' })
  return out
}
function gradeColor(s) { return s >= 85 ? 'var(--ok)' : s >= 65 ? 'var(--teal)' : s >= 45 ? 'var(--warn)' : 'var(--bad)' }
function rulesetLabel(rs) { return rs === 'GENERAL' ? 'General-user rules' : 'Technical-user rules' }
function cap(s) { return (s || '').charAt(0) + (s || '').slice(1).toLowerCase() }

// Extra: same gibberish check the backend does, copied here so the warning shows the instant they type it
function readableWord(w) {
  const v = (w.match(/[aeiou]/g) || []).length
  if (v === 0) return false
  const maxRun = Math.max(...w.split(/[aeiou]/).map((s) => s.length))
  const vr = v / w.length
  return maxRun <= 4 && vr >= 0.15 && vr <= 0.85
}
function looksGibberish(text) {
  const tokens = (text || '').toLowerCase().split(/\s+/).map((w) => w.replace(/[^a-z]/g, ''))
  // catches one long space-less mash (like "daksldnalnsalfnasfljnads") that the ratio check below would slip past
  if (tokens.some((w) => w.length >= 8 && !readableWord(w))) return true
  const words = tokens.filter((w) => w.length >= 3)
  if (words.length < 2) return false
  return words.filter(readableWord).length / words.length < 0.4
}
