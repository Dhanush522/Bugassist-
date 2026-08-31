import client from './client'

export const usersApi = {
  developers: () => client.get('/users/developers').then((r) => r.data),
  all: () => client.get('/users').then((r) => r.data),
  team: () => client.get('/users/team').then((r) => r.data),

  // soft-delete, doesn't actually wipe the row on the backend
  remove: (id) => client.delete(`/users/${id}`).then((r) => r.data),

  // block is a temporary suspension, not a delete
  block: (id) => client.put(`/users/${id}/block`).then((r) => r.data),
  unblock: (id) => client.put(`/users/${id}/unblock`).then((r) => r.data),
  setRole: (id, role) => client.put(`/users/${id}/role`, { role }).then((r) => r.data),
  setSpecialty: (id, specialty) => client.put(`/users/${id}/specialty`, { specialty }).then((r) => r.data),

  updateProfile: (payload) => client.put('/users/me/profile', payload).then((r) => r.data),
  updateSkills: (skills) => client.put('/users/me/skills', { skills }).then((r) => r.data),

  // invite codes let new signups join with a role/specialty already set, instead of defaulting to reporter
  createInvite: (role, specialty) =>
    client.post('/users/invite-codes', { role, specialty }).then((r) => r.data),
  listInvites: () => client.get('/users/invite-codes').then((r) => r.data),
}
