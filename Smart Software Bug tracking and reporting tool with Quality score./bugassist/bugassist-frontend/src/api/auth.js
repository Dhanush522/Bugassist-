import client from './client'

export const authApi = {
  login: (email, password) =>
    client.post('/auth/login', { email, password }).then((r) => r.data),

  register: (name, email, password, role) =>
    client.post('/auth/register', { name, email, password, role }).then((r) => r.data),

  me: () => client.get('/auth/me').then((r) => r.data),
}
