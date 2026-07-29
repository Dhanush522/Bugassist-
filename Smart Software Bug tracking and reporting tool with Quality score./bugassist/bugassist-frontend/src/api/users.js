import client from './client'

export const usersApi = {
  developers: () => client.get('/users/developers').then((r) => r.data),
  all: () => client.get('/users').then((r) => r.data),

  // Admin assigns a role to a user (roles are not chosen at signup).
  setRole: (id, role) => client.put(`/users/${id}/role`, { role }).then((r) => r.data),
}
