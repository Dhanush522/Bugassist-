import { useEffect, useRef, useState } from 'react'
import { Icon } from './ui'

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

// Bug Report Help chatbox (desirable requirement #1). Guides users on writing
// a better report; never edits their submission.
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
    { from: 'bot', text: "Hi! I'm the Bug Report Helper. Pick a question below — I guide you on writing a clearer report, and never change what you wrote." },
  ])
  const logRef = useRef()

  useEffect(() => {
    if (logRef.current) logRef.current.scrollTop = logRef.current.scrollHeight
  }, [log, open])

  const ask = (q) => {
    setLog((l) => [...l, { from: 'me', text: q }])
    setTimeout(() => setLog((l) => [...l, { from: 'bot', text: CHAT_KB[q] }]), 260)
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
          </div>
          <div className="chat-quick">
            {Object.keys(CHAT_KB).map((q) => (
              <button key={q} onClick={() => ask(q)}>{q}</button>
            ))}
          </div>
        </div>
      )}
      <button className="chat-btn" onClick={() => setOpen((o) => !o)} title="Bug Report Helper">
        <Icon name={open ? 'x' : 'chat'} size={24} />
      </button>
    </div>
  )
}
