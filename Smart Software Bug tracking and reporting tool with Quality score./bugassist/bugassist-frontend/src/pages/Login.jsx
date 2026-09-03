import { useState, useEffect, useRef } from 'react'
import { useNavigate } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'
import { useToast } from '../context/ToastContext'
import { apiError } from '../api/client'

// Essential 1: login + create-account screen. This one page also does all my Extra auth
// bits - the OTP code step, finish sign-up with a company id, forgot/reset password, the
// pending-approval message, and the Google button. The `step` state switches between them.

const GOOGLE_CLIENT_ID = import.meta.env.VITE_GOOGLE_CLIENT_ID

// rough password strength bar - a point for length + one per character type.
// it's only a hint, the backend only wants 4 chars so I never actually block on it.
function passwordStrength(pw) {
  if (!pw) return null
  let score = 0
  if (pw.length >= 8) score++
  if (/[a-z]/.test(pw)) score++
  if (/[A-Z]/.test(pw)) score++
  if (/\d/.test(pw)) score++
  if (/[^A-Za-z0-9]/.test(pw)) score++
  if (score <= 2) return { label: 'Weak', pct: 33, color: 'var(--bad)' }
  if (score <= 3) return { label: 'Fair', pct: 66, color: 'var(--warn)' }
  return { label: 'Strong', pct: 100, color: 'var(--ok)' }
}

export default function Login() {
  const { login, register, finish, verifyRegistration, verifyLogin, resend, forgotPassword, resetPassword, googleSignIn } = useAuth()
  const { push } = useToast()
  const navigate = useNavigate()
  const [mode, setMode] = useState('login')     // 'login' | 'register'
  const [step, setStep] = useState('creds')     // 'creds' | 'otp' | 'forgot' | 'reset' | 'pending' | 'finish'
  const [name, setName] = useState('')
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [confirm, setConfirm] = useState('')
  const [newPassword, setNewPassword] = useState('')
  const [companyId, setCompanyId] = useState('')
  const [pending, setPending] = useState(null)  // { email, purpose, message, devCode }
  const [pendingMsg, setPendingMsg] = useState('')  // message shown on the 'pending' approval step
  const [code, setCode] = useState('')
  const [err, setErr] = useState('')
  const [busy, setBusy] = useState(false)
  const googleRef = useRef(null)
  const cap = (s) => (s || '').charAt(0) + (s || '').slice(1).toLowerCase()
  const strength = mode === 'register' ? passwordStrength(password) : null

  // Extra (Google sign-in): draw the Google button on the creds step once their script
  // loads. If there's no client id in .env I just skip it all and hide the feature.
  useEffect(() => {
    if (!GOOGLE_CLIENT_ID || step !== 'creds') return

    const onCredential = async (response) => {
      setErr('')
      try {
        await googleSignIn(response.credential)
        navigate('/')
      } catch (e) {
        setErr(apiError(e, 'Google sign-in failed. Please try again.'))
      }
    }

    const render = () => {
      if (!window.google?.accounts?.id || !googleRef.current) return
      window.google.accounts.id.initialize({ client_id: GOOGLE_CLIENT_ID, callback: onCredential })
      googleRef.current.innerHTML = ''
      window.google.accounts.id.renderButton(googleRef.current, { theme: 'outline', size: 'large', width: 320 })
    }

    if (window.google?.accounts?.id) { render(); return }

    // add Google's script once, then draw the button when it finishes loading
    let s = document.querySelector('script[src="https://accounts.google.com/gsi/client"]')
    if (!s) {
      s = document.createElement('script')
      s.src = 'https://accounts.google.com/gsi/client'
      s.async = true
      s.defer = true
      document.head.appendChild(s)
    }
    s.addEventListener('load', render)
    return () => s.removeEventListener('load', render)
  }, [step, mode])

  // works out which screen to show next based on what the backend says
  const afterStep = (s) => {
    if (s.status === 'AUTHENTICATED') { navigate('/'); return }
    // Extra: a brand-new registration lands in PENDING_APPROVAL - no OTP yet, they have to
    // wait for an admin to give them a role + email a company id before they can finish
    if (s.status === 'PENDING_APPROVAL') {
      setPendingMsg(s.message || '')
      setStep('pending')
      return
    }
    // otherwise it's OTP_SENT, so drop them onto the code-entry step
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
        if (password !== confirm) {
          setErr('Passwords do not match.'); setBusy(false); return
        }
        afterStep(await register(name.trim(), email.trim(), password))
      }
    } catch (e) {
      setErr(apiError(e, 'Could not continue. Check your details and that the backend is running.'))
    } finally { setBusy(false) }
  }

  // Extra (finish sign-up): they've got their company id now, so swap email+id for an OTP
  // and reuse the same 'otp' step. I keep companyId set so submitCode's
  // verifyRegistration(pending.email, code, companyId) call still works without changes.
  const submitFinish = async () => {
    setErr(''); setBusy(true)
    try {
      if (!email.trim() || !companyId.trim()) {
        setErr('Enter the email you registered with and the company ID you were emailed.'); setBusy(false); return
      }
      const s = await finish(email.trim(), companyId.trim())
      setPending({ email: s.email, purpose: s.purpose || 'VERIFY_EMAIL', message: s.message, devCode: s.devCode })
      setCode('')
      setStep('otp')
    } catch (e) {
      setErr(apiError(e, 'Could not start sign-up. Check your email and company ID.'))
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
      // Extra: no separate resend for reset codes, so I just call forgot-password again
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

            {GOOGLE_CLIENT_ID && (
              <>
                <div ref={googleRef} style={{ display: 'flex', justifyContent: 'center', marginBottom: 14 }} />
                <div style={{ display: 'flex', alignItems: 'center', gap: 10, margin: '4px 0 16px' }}>
                  <div style={{ flex: 1, height: 1, background: 'var(--line)' }} />
                  <span style={{ fontSize: 11.5, color: 'var(--faint)', textTransform: 'uppercase', letterSpacing: 1 }}>or</span>
                  <div style={{ flex: 1, height: 1, background: 'var(--line)' }} />
                </div>
              </>
            )}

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
              {strength && (
                <div style={{ display: 'flex', alignItems: 'center', gap: 8, marginTop: 7 }}>
                  <div style={{ flex: 1, height: 5, borderRadius: 3, background: 'var(--line)', overflow: 'hidden' }}>
                    <div style={{ width: `${strength.pct}%`, height: '100%', background: strength.color, transition: 'width .2s, background .2s' }} />
                  </div>
                  <span style={{ fontSize: 11.5, fontWeight: 600, color: strength.color, minWidth: 40, textAlign: 'right' }}>{strength.label}</span>
                </div>
              )}
            </div>

            {mode === 'register' && (
              <div className="field">
                <label>Confirm password</label>
                <input className="inp" type="password" value={confirm}
                  onChange={(e) => setConfirm(e.target.value)}
                  onKeyDown={(e) => { if (e.key === 'Enter') submitCreds() }} placeholder="••••••" />
              </div>
            )}

            {mode === 'login' && (
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 8, marginTop: -6, marginBottom: 12 }}>
                <button onClick={() => { setStep('finish'); setErr('') }}
                  style={{ color: 'var(--accent)', fontWeight: 600, fontSize: 12.5 }}>
                  Have a company ID? Finish sign-up
                </button>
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

        {step === 'pending' && (
          <>
            <div style={{ fontWeight: 700, fontSize: 15, marginBottom: 4 }}>Almost there — awaiting approval</div>
            <div style={{ fontSize: 12.5, color: 'var(--muted)', marginBottom: 14 }}>
              {pendingMsg || 'Thanks for registering! An admin needs to approve your account and email you a company ID. Once you have it, come back and use "Finish sign-up".'}
            </div>
            <button className="btn pri" style={{ width: '100%', justifyContent: 'center' }} onClick={backToCreds}>
              Back to sign in
            </button>
          </>
        )}

        {step === 'finish' && (
          <>
            <div style={{ fontWeight: 700, fontSize: 15, marginBottom: 4 }}>Finish sign-up</div>
            <div style={{ fontSize: 12.5, color: 'var(--muted)', marginBottom: 14 }}>
              Enter the email you registered with and the company ID your admin emailed you. We'll send a code to verify and activate your account.
            </div>
            <div className="field">
              <label>Email</label>
              <input className="inp" value={email} onChange={(e) => setEmail(e.target.value)}
                onKeyDown={(e) => { if (e.key === 'Enter') submitFinish() }} placeholder="you@bugassist.dev" />
            </div>
            <div className="field">
              <label>Company ID</label>
              <input className="inp mono" value={companyId}
                onChange={(e) => setCompanyId(e.target.value.toUpperCase())}
                onKeyDown={(e) => { if (e.key === 'Enter') submitFinish() }} placeholder="e.g. DEV-7K2P9Q" />
            </div>

            {err && <div style={{ color: 'var(--rose)', fontSize: 12.5, marginBottom: 12 }}>{err}</div>}

            <button className="btn pri" style={{ width: '100%', justifyContent: 'center' }} onClick={submitFinish} disabled={busy}>
              {busy ? 'Sending…' : 'Send code'}
            </button>
            <div style={{ marginTop: 12, fontSize: 12.5 }}>
              <button onClick={backToCreds} style={{ color: 'var(--faint)' }}>← Back to sign in</button>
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
                <label>Company ID <span style={{ color: 'var(--faint)', fontWeight: 500 }}>(optional)</span></label>
                <input className="inp mono" value={companyId}
                  onChange={(e) => setCompanyId(e.target.value.toUpperCase())}
                  placeholder="e.g. DEV-7K2P9Q" />
                <div className="hint">If your admin gave you a company ID, enter it to join as a developer or tester. Leave blank for a normal account.</div>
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
      </div>
    </div>
  )
}
