// Two things live here: my generic Modal (Esc to close, click the backdrop to close) and
// the ChatHelper - Desirable 1, the little help chat box that gives report-writing tips.
import { useEffect, useRef, useState } from 'react'
import { Icon } from './ui'
import { assistantApi } from '../api/assistant'

// plain reusable popup - used by the report form, bug detail, projects, etc.
export function Modal({ title, icon, onClose, children, foot, wide }) {
  useEffect(() => {
    const h = (e) => { if (e.key === 'Escape') onClose() }
    window.addEventListener('keydown', h)
    return () => window.removeEventListener('keydown', h)
  }, [onClose])

  return (
    <div className="scrim" onMouseDown={(e) => { if (e.target === e.currentTarget) onClose() }}>
      <div className={'modal' + (wide ? ' wide' : '')}>
        <div className="mhead">
          {icon && <Icon name={icon} size={20} />}
          <h3 style={{ fontSize: 16 }}>{title}</h3>
          <button className="x" onClick={onClose}>×</button>
        </div>
        <div className="mbody">{children}</div>
        {foot && <div className="mfoot">{foot}</div>}
      </div>
    </div>
  )
}

// Desirable 1: the floating help chat. Just gives advice on writing a good report -
// it never touches the actual form fields. These are the canned answers for the
// quick-question buttons; typed questions go to the backend AI instead.
const CHAT_KB = {
  'How do I write good steps to reproduce?':
    'List each action on its own numbered line, starting from a clean state. Example:\n1. Login as a standard user\n2. Open the Orders page\n3. Click "Export"\n4. Observe the error. Anyone should be able to follow them without guessing.',
  'What is expected vs actual result?':
    'Expected = what should happen if the app worked correctly. Actual = what really happened. The gap between them is the bug. Keep both to one or two clear sentences.',
  'What environment details matter?':
    'Browser and version, device type, and operating system. For backend bugs, add the environment (prod/staging) and any request IDs. This helps developers reproduce on the right setup.',
  'Why attach a screenshot?':
    'A screenshot or short screen recording shows the problem instantly and removes ambiguity. Attach the error screen, and if there is a console/log error, paste that text too.',
  'How is my quality score calculated?':
    'Points are awarded for a clear title, detailed description, 2+ reproduction steps, expected & actual results, environment, category, severity, evidence, and logs. Fill more of these to raise the score — the checklist on the form shows exactly what is missing.',
}

export function ChatHelper() {
  const [open, setOpen] = useState(false)
  const [log, setLog] = useState([
    { from: 'bot', text: "Hi! I'm the Bug Report Helper. Ask me anything about writing a clearer report, or pick a question below. I only guide you — I never change what you wrote." },
  ])
  const [input, setInput] = useState('')
  const [busy, setBusy] = useState(false)
  const [showQuick, setShowQuick] = useState(true)
  const logRef = useRef()

  useEffect(() => {
    if (logRef.current) logRef.current.scrollTop = logRef.current.scrollHeight
  }, [log, open])

  // clicking a suggested question just grabs the canned answer above, no API call
  const ask = (q) => {
    setLog((l) => [...l, { from: 'me', text: q }])
    setTimeout(() => setLog((l) => [...l, { from: 'bot', text: CHAT_KB[q] }]), 220)
  }

  // anything they type goes to the backend - uses Ollama if it's running, else drops back to my rule-based answers
  const send = async () => {
    const q = input.trim()
    if (!q || busy) return
    setInput('')
    setShowQuick(false)   // once they start typing, hide the quick-question buttons
    setLog((l) => [...l, { from: 'me', text: q }])
    setBusy(true)
    try {
      const { answer } = await assistantApi.help(q)
      setLog((l) => [...l, { from: 'bot', text: answer }])
    } catch {
      setLog((l) => [...l, { from: 'bot', text: 'Sorry, I could not reach the assistant. Try one of the quick questions below.' }])
    } finally {
      setBusy(false)
    }
  }

  return (
    <div className="chat">
      {open && (
        <div className="chat-panel">
          <div className="chat-head">
            <Icon name="lightbulb" size={18} />
            <b style={{ fontSize: 14 }}>Bug Report Helper</b>
            <button className="x" style={{ marginLeft: 'auto' }} onClick={() => setOpen(false)}>×</button>
          </div>
          <div className="chat-log" ref={logRef}>
            {log.map((m, i) => (
              <div key={i} className={'msg ' + (m.from === 'bot' ? 'bot' : 'me')}>{m.text}</div>
            ))}
            {busy && <div className="msg bot">…</div>}
          </div>
          <button className="chat-suggest-toggle" onClick={() => setShowQuick((v) => !v)}>
            <Icon name="lightbulb" size={13} />Suggested questions
            <span className="chev">{showQuick ? '▾' : '▸'}</span>
          </button>
          {showQuick && (
            <div className="chat-quick">
              {Object.keys(CHAT_KB).map((q) => (
                <button key={q} onClick={() => { ask(q); setShowQuick(false) }}>{q}</button>
              ))}
            </div>
          )}
          <div className="chat-input">
            <input value={input} placeholder="Ask a question…"
              onChange={(e) => setInput(e.target.value)}
              onKeyDown={(e) => { if (e.key === 'Enter') send() }} />
            <button className="btn pri sm" onClick={send} disabled={busy || !input.trim()}>Send</button>
          </div>
        </div>
      )}
      <button className="chat-btn" onClick={() => setOpen((o) => !o)} title="Bug Report Helper">
        <Icon name={open ? 'x' : 'chat'} size={24} />
      </button>
    </div>
  )
}
