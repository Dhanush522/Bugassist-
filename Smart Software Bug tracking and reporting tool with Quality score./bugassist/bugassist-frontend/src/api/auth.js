import client from './client'

export const authApi = {
  // login/register both just return an AuthStep object: { status, email, purpose, message, devCode, token, user }
  // status is usually OTP_SENT here, then verifyLogin/verifyRegistration below flips it to AUTHENTICATED
  login: (email, password) =>
    client.post('/auth/login', { email, password }).then((r) => r.data),

  register: (name, email, password, role) =>
    client.post('/auth/register', { name, email, password, role }).then((r) => r.data),

  // sends the OTP code the user typed in, gets back an AuthStep (AUTHENTICATED if it matched)
  verifyRegistration: (email, code, companyId) =>
    client.post('/auth/register/verify', { email, code, companyId }).then((r) => r.data),

  verifyLogin: (email, code) =>
    client.post('/auth/login/verify', { email, code }).then((r) => r.data),

  resend: (email, purpose) =>
    client.post('/auth/resend', { email, purpose }).then((r) => r.data),

  // forgot password flow: this emails the reset code, resetPassword below applies it
  forgotPassword: (email) =>
    client.post('/auth/forgot-password', { email }).then((r) => r.data),

  resetPassword: (email, code, newPassword) =>
    client.post('/auth/reset-password', { email, code, newPassword }).then((r) => r.data),

  me: () => client.get('/auth/me').then((r) => r.data),
}
