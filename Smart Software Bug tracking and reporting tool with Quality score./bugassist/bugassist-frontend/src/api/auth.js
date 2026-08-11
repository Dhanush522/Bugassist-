import client from './client'

export const authApi = {
  // Step 1s — return an AuthStep: { status, email, purpose, message, devCode, token, user }
  login: (email, password) =>
    client.post('/auth/login', { email, password }).then((r) => r.data),

  register: (name, email, password, role) =>
    client.post('/auth/register', { name, email, password, role }).then((r) => r.data),

  // Step 2s — verify a one-time code, return an AuthStep (AUTHENTICATED on success)
  verifyRegistration: (email, code, companyId) =>
    client.post('/auth/register/verify', { email, code, companyId }).then((r) => r.data),

  verifyLogin: (email, code) =>
    client.post('/auth/login/verify', { email, code }).then((r) => r.data),

  resend: (email, purpose) =>
    client.post('/auth/resend', { email, purpose }).then((r) => r.data),

  // Password reset — step 1 emails a code, step 2 sets the new password (and signs in)
  forgotPassword: (email) =>
    client.post('/auth/forgot-password', { email }).then((r) => r.data),

  resetPassword: (email, code, newPassword) =>
    client.post('/auth/reset-password', { email, code, newPassword }).then((r) => r.data),

  me: () => client.get('/auth/me').then((r) => r.data),
}
