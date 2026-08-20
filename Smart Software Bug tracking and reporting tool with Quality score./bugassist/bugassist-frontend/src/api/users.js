import client from './client'

export const usersApi = {
  developers: () => client.get('/users/developers').then((r) => r.data),
  all: () => client.get('/users').then((r) => r.data),
  team: () => client.get('/users/team').then((r) => r.data),

  updateProfile: (payload) => client.put('/users/me/profile', payload).then((r) => r.data),
  updateSkills: (skills) => client.put('/users/me/skills', { skills }).then((r) => r.data),

  // admin company IDs
  createInvite: (role, specialty) =>
    client.post('/users/invite-codes', { role, specialty }).then((r) => r.data),
  listInvites: () => client.get('/users/invite-codes').then((r) => r.data),
}
