import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'
import { apiError } from '../api/client'

export default function Login() {
  const { login, register } = useAuth()
  const navigate = useNavigate()
  const [mode, setMode] = useState('login')
  const [name, setName] = useState('')
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [role, setRole] = useState('reporter')
  const [err, setErr] = useState('')
  const [busy, setBusy] = useState(false)

  const submit = async () => {
    setErr('')
    setBusy(true)
    try {
      if (mode === 'login') {
        await login(email.trim(), password)
      } else {
        if (!name.trim() || !email.trim() || password.length < 4) {
          setErr('Enter a name, email, and a password of at least 4 characters.')
          setBusy(false)
          return
        }
        await register(name.trim(), email.trim(), password, role.toUpperCase())
      }
      navigate('/')
    } catch (e) {
      setErr(apiError(e, 'Could not sign you in. Check your details and that the backend is running.'))
    } finally {
      setBusy(false)
    }
  }

  const fill = (e, p) => { setEmail(e); setPassword(p); setMode('login'); setErr('') }

  return (
    <div className="login-wrap">
      <div className="card login-card">
        <div style={{ display: 'flex', alignItems: 'center', gap: 11, marginBottom: 20 }}>
          <div className="logo">B</div>
          <div>
            <b style={{ fontSize: 20 }}>BugAssist</b>
            <div style={{ color: 'var(--faint)', fontSize: 12 }}>Structured bug reporting &amp; explainable triage</div>
          </div>
        </div>

        <div className="seg" style={{ marginBottom: 18 }}>
          <button className={mode === 'login' ? 'on' : ''} onClick={() => { setMode('login'); setErr('') }}>Sign in</button>
          <button className={mode === 'register' ? 'on' : ''} onClick={() => { setMode('register'); setErr('') }}>Create account</button>
        </div>

        {mode === 'register' && (
          <div className="field">
            <label>Full name</label>
            <input className="inp" value={name} onChange={(e) => setName(e.target.value)} placeholder="Jane Doe" />
          </div>
        )}

        <div className="field">
          <label>Email</label>
          <input className="inp" value={email} onChange={(e) => setEmail(e.target.value)} placeholder="you@bugassist.dev" />
        </div>

        <div className="field">
          <label>Password</label>
          <input className="inp" type="password" value={password}
            onChange={(e) => setPassword(e.target.value)}
            onKeyDown={(e) => { if (e.key === 'Enter') submit() }} placeholder="••••••" />
        </div>

        {mode === 'register' && (
          <div className="field">
            <label>I am a…</label>
            <div className="seg">
              {['reporter', 'developer', 'admin'].map((r) => (
                <button key={r} className={role === r ? 'on' : ''} onClick={() => setRole(r)}>
                  {r.charAt(0).toUpperCase() + r.slice(1)}
                </button>
              ))}
            </div>
          </div>
        )}

        {err && <div style={{ color: 'var(--rose)', fontSize: 12.5, marginBottom: 12 }}>{err}</div>}

        <button className="btn pri" style={{ width: '100%', justifyContent: 'center' }} onClick={submit} disabled={busy}>
          {busy ? 'Please wait…' : mode === 'login' ? 'Sign in' : 'Create account'}
        </button>

        <div className="demo-accts">
          <div style={{ marginBottom: 6, fontWeight: 600 }}>Demo accounts (click to fill):</div>
          <div style={{ display: 'flex', flexDirection: 'column', gap: 4 }}>
            <div><button onClick={() => fill('admin@bugassist.dev', 'admin123')}>Admin</button> — admin@bugassist.dev</div>
            <div><button onClick={() => fill('kai@bugassist.dev', 'dev123')}>Developer</button> — kai@bugassist.dev</div>
            <div><button onClick={() => fill('priya@bugassist.dev', 'rep123')}>Reporter</button> — priya@bugassist.dev</div>
          </div>
        </div>
      </div>
    </div>
  )
}
