import client from './client'

export const usersApi = {
  developers: () => client.get('/users/developers').then((r) => r.data),
  all: () => client.get('/users').then((r) => r.data),

  // Admin assigns a role to a user (roles are not chosen at signup).
  setRole: (id, role) => client.put(`/users/${id}/role`, { role }).then((r) => r.data),

  // Self-service profile.
  updateProfile: (payload) => client.put('/users/me/profile', payload).then((r) => r.data),
  updateSkills: (skills) => client.put('/users/me/skills', { skills }).then((r) => r.data),

  // admin company IDs (developer onboarding codes)
  createInvite: () => client.post('/users/invite-codes').then((r) => r.data),
  listInvites: () => client.get('/users/invite-codes').then((r) => r.data),
}
