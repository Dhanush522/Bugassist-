import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'
import { useToast } from '../context/ToastContext'
import { apiError } from '../api/client'

export default function Login() {
  const { login, register, verifyRegistration, verifyLogin, resend, forgotPassword, resetPassword } = useAuth()
  const { push } = useToast()
  const navigate = useNavigate()
  const [mode, setMode] = useState('login')     // 'login' | 'register'
  const [step, setStep] = useState('creds')     // 'creds' | 'otp' | 'forgot' | 'reset'
  const [name, setName] = useState('')
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [newPassword, setNewPassword] = useState('')
  const [pending, setPending] = useState(null)  // { email, purpose, message, devCode }
  const [code, setCode] = useState('')
  const [companyId, setCompanyId] = useState('')  // optional developer onboarding code (VERIFY_EMAIL only)
  const [err, setErr] = useState('')
  const [busy, setBusy] = useState(false)
  const cap = (s) => (s || '').charAt(0) + (s || '').slice(1).toLowerCase()

  const afterStep = (s) => {
    if (s.status === 'AUTHENTICATED') { navigate('/'); return }
    // OTP_SENT
    setPending({ email: s.email, purpose: s.purpose, message: s.message, devCode: s.devCode })
    setCode('')
    setStep('otp')
  }

  const submitCreds = async () => {
    setErr(''); setBusy(true)
    try {
      if (mode === 'login') {
        afterStep(await login(email.trim(), password))
      } else {
        if (!name.trim() || !email.trim() || password.length < 4) {
          setErr('Enter a name, email, and a password of at least 4 characters.'); setBusy(false); return
        }
        // Role is NOT chosen at signup — every new account is a reporter; an admin assigns roles later.
        afterStep(await register(name.trim(), email.trim(), password))
      }
    } catch (e) {
      setErr(apiError(e, 'Could not continue. Check your details and that the backend is running.'))
    } finally { setBusy(false) }
  }

  const submitCode = async () => {
    setErr(''); setBusy(true)
    try {
      const step2 = pending.purpose === 'VERIFY_EMAIL'
        ? await verifyRegistration(pending.email, code.trim(), companyId.trim())
        : await verifyLogin(pending.email, code.trim())
      if (step2.status === 'AUTHENTICATED') {
        if (step2.user) push(`Welcome ${step2.user.name} (${cap(step2.user.role)})`, 'ok')
        navigate('/')
      }
    } catch (e) {
      setErr(apiError(e, 'That code was not accepted.'))
    } finally { setBusy(false) }
  }

  const submitForgot = async () => {
    setErr(''); setBusy(true)
    try {
      if (!email.trim()) { setErr('Enter the email for your account.'); setBusy(false); return }
      const s = await forgotPassword(email.trim())
      setPending({ email: s.email, purpose: s.purpose, message: s.message, devCode: s.devCode })
      setCode(''); setNewPassword('')
      setStep('reset')
    } catch (e) {
      setErr(apiError(e, 'Could not start the reset. Check the email and that the backend is running.'))
    } finally { setBusy(false) }
  }

  const submitReset = async () => {
    setErr(''); setBusy(true)
    try {
      if (code.length < 6) { setErr('Enter the 6-digit code.'); setBusy(false); return }
      if (newPassword.length < 4) { setErr('Your new password must be at least 4 characters.'); setBusy(false); return }
      const s = await resetPassword(pending.email, code.trim(), newPassword)
      if (s.status === 'AUTHENTICATED') {
        if (s.user) push(`Welcome back, ${s.user.name}`, 'ok')
        navigate('/')
      }
    } catch (e) {
      setErr(apiError(e, 'That code was not accepted.'))
    } finally { setBusy(false) }
  }

  const doResend = async () => {
    setErr('')
    try {
      const s = pending.purpose === 'RESET_PASSWORD'
        ? await forgotPassword(pending.email)
        : await resend(pending.email, pending.purpose)
      setPending({ email: s.email, purpose: s.purpose, message: 'A new code has been sent.', devCode: s.devCode })
    } catch (e) { setErr(apiError(e)) }
  }

  const backToCreds = () => { setStep('creds'); setErr(''); setCode(''); setNewPassword('') }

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

        {step === 'creds' && (
          <>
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
                onKeyDown={(e) => { if (e.key === 'Enter') submitCreds() }} placeholder="••••••" />
            </div>

            {mode === 'register' && (
              <div style={{ fontSize: 12, color: 'var(--faint)', marginBottom: 12 }}>
                New accounts are created as <b>Reporters</b>. Developer and admin roles are assigned by an administrator.
              </div>
            )}

            {mode === 'login' && (
              <div style={{ textAlign: 'right', marginTop: -6, marginBottom: 12 }}>
                <button onClick={() => { setStep('forgot'); setErr('') }}
                  style={{ color: 'var(--accent)', fontWeight: 600, fontSize: 12.5 }}>
                  Forgot password?
                </button>
              </div>
            )}

            {err && <div style={{ color: 'var(--rose)', fontSize: 12.5, marginBottom: 12 }}>{err}</div>}

            <button className="btn pri" style={{ width: '100%', justifyContent: 'center' }} onClick={submitCreds} disabled={busy}>
              {busy ? 'Please wait…' : mode === 'login' ? 'Sign in' : 'Create account'}
            </button>
          </>
        )}

        {step === 'otp' && pending && (
          <>
            <div style={{ fontWeight: 700, fontSize: 15, marginBottom: 4 }}>
              {pending.purpose === 'VERIFY_EMAIL' ? 'Verify your email' : 'Two-factor verification'}
            </div>
            <div style={{ fontSize: 12.5, color: 'var(--muted)', marginBottom: 14 }}>{pending.message}</div>

            {pending.devCode && (
              <div className="tip-box" style={{ marginBottom: 14 }}>
                <h4>Dev mode (no email configured)</h4>
                <div style={{ fontSize: 12.5, color: 'var(--muted)' }}>
                  Your code is <b style={{ color: 'var(--ink)', fontSize: 15, letterSpacing: 2 }}>{pending.devCode}</b>
                </div>
              </div>
            )}

            <div className="field">
              <label>6-digit code</label>
              <input className="inp mono" value={code} inputMode="numeric" maxLength={6}
                onChange={(e) => setCode(e.target.value.replace(/\D/g, ''))}
                onKeyDown={(e) => { if (e.key === 'Enter') submitCode() }}
                placeholder="••••••" style={{ letterSpacing: 6, fontSize: 18, textAlign: 'center' }} />
            </div>

            {pending.purpose === 'VERIFY_EMAIL' && (
              <div className="field">
                <label>Company ID <span style={{ color: 'var(--faint)', fontWeight: 400 }}>(optional)</span></label>
                <input className="inp mono" value={companyId}
                  onChange={(e) => setCompanyId(e.target.value.toUpperCase())}
                  placeholder="DEV-XXXXXX" />
                <div style={{ fontSize: 11.5, color: 'var(--faint)', marginTop: 4 }}>
                  If your admin gave you a company ID, enter it to join as a developer.
                </div>
              </div>
            )}

            {err && <div style={{ color: 'var(--rose)', fontSize: 12.5, marginBottom: 12 }}>{err}</div>}

            <button className="btn pri" style={{ width: '100%', justifyContent: 'center' }} onClick={submitCode} disabled={busy || code.length < 6}>
              {busy ? 'Verifying…' : 'Verify'}
            </button>
            <div style={{ display: 'flex', justifyContent: 'space-between', marginTop: 12, fontSize: 12.5 }}>
              <button onClick={backToCreds} style={{ color: 'var(--faint)' }}>← Back</button>
              <button onClick={doResend} style={{ color: 'var(--accent)', fontWeight: 600 }}>Resend code</button>
            </div>
          </>
        )}

        {step === 'forgot' && (
          <>
            <div style={{ fontWeight: 700, fontSize: 15, marginBottom: 4 }}>Reset your password</div>
            <div style={{ fontSize: 12.5, color: 'var(--muted)', marginBottom: 14 }}>
              Enter your account email and we'll send you a 6-digit code to set a new password.
            </div>
            <div className="field">
              <label>Email</label>
              <input className="inp" value={email} onChange={(e) => setEmail(e.target.value)}
                onKeyDown={(e) => { if (e.key === 'Enter') submitForgot() }} placeholder="you@bugassist.dev" />
            </div>
            {err && <div style={{ color: 'var(--rose)', fontSize: 12.5, marginBottom: 12 }}>{err}</div>}
            <button className="btn pri" style={{ width: '100%', justifyContent: 'center' }} onClick={submitForgot} disabled={busy}>
              {busy ? 'Sending…' : 'Send reset code'}
            </button>
            <div style={{ marginTop: 12, fontSize: 12.5 }}>
              <button onClick={backToCreds} style={{ color: 'var(--faint)' }}>← Back to sign in</button>
            </div>
          </>
        )}

        {step === 'reset' && pending && (
          <>
            <div style={{ fontWeight: 700, fontSize: 15, marginBottom: 4 }}>Choose a new password</div>
            <div style={{ fontSize: 12.5, color: 'var(--muted)', marginBottom: 14 }}>{pending.message}</div>

            {pending.devCode && (
              <div className="tip-box" style={{ marginBottom: 14 }}>
                <h4>Dev mode (no email configured)</h4>
                <div style={{ fontSize: 12.5, color: 'var(--muted)' }}>
                  Your code is <b style={{ color: 'var(--ink)', fontSize: 15, letterSpacing: 2 }}>{pending.devCode}</b>
                </div>
              </div>
            )}

            <div className="field">
              <label>6-digit code</label>
              <input className="inp mono" value={code} inputMode="numeric" maxLength={6}
                onChange={(e) => setCode(e.target.value.replace(/\D/g, ''))}
                placeholder="••••••" style={{ letterSpacing: 6, fontSize: 18, textAlign: 'center' }} />
            </div>
            <div className="field">
              <label>New password</label>
              <input className="inp" type="password" value={newPassword}
                onChange={(e) => setNewPassword(e.target.value)}
                onKeyDown={(e) => { if (e.key === 'Enter') submitReset() }} placeholder="At least 4 characters" />
            </div>

            {err && <div style={{ color: 'var(--rose)', fontSize: 12.5, marginBottom: 12 }}>{err}</div>}

            <button className="btn pri" style={{ width: '100%', justifyContent: 'center' }} onClick={submitReset} disabled={busy || code.length < 6}>
              {busy ? 'Updating…' : 'Set new password & sign in'}
            </button>
            <div style={{ display: 'flex', justifyContent: 'space-between', marginTop: 12, fontSize: 12.5 }}>
              <button onClick={backToCreds} style={{ color: 'var(--faint)' }}>← Back</button>
              <button onClick={doResend} style={{ color: 'var(--accent)', fontWeight: 600 }}>Resend code</button>
            </div>
          </>
        )}
      </div>
    </div>
  )
}
