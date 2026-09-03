// Essential 1: login + registration calls. Extra stuff bolted on: OTP 2FA, finish
// sign-up with a company id, forgot/reset password, Google sign-in. All hits /auth/*.
import client from './client'

export const authApi = {
  // login + register both hand back an AuthStep: { status, email, purpose, message, devCode, token, user }
  // status is usually OTP_SENT at first, then the verify calls below flip it to AUTHENTICATED
  login: (email, password) =>
    client.post('/auth/login', { email, password }).then((r) => r.data),

  register: (name, email, password, role) =>
    client.post('/auth/register', { name, email, password, role }).then((r) => r.data),

  // Extra: finish sign-up for a pending user - they punch in their email + the company id
  // an admin emailed them, and this fires the OTP so they can verify and get switched on
  finish: (email, companyId) => client.post('/auth/finish', { email, companyId }).then((r) => r.data),

  // Extra (OTP 2FA): send the code the user typed, get back an AuthStep (AUTHENTICATED if it matched)
  verifyRegistration: (email, code, companyId) =>
    client.post('/auth/register/verify', { email, code, companyId }).then((r) => r.data),

  verifyLogin: (email, code) =>
    client.post('/auth/login/verify', { email, code }).then((r) => r.data),

  resend: (email, purpose) =>
    client.post('/auth/resend', { email, purpose }).then((r) => r.data),

  // Extra (password reset): this one emails the reset code, resetPassword below actually applies it
  forgotPassword: (email) =>
    client.post('/auth/forgot-password', { email }).then((r) => r.data),

  resetPassword: (email, code, newPassword) =>
    client.post('/auth/reset-password', { email, code, newPassword }).then((r) => r.data),

  // Extra (Google sign-in): trade a Google ID token for the same AUTHENTICATED AuthStep a normal login gives
  google: (idToken) => client.post('/auth/google', { idToken }).then((r) => r.data),

  me: () => client.get('/auth/me').then((r) => r.data),
}
