// Essential 2 + Extra: everything about users/roles. Dev list for assignment, team page,
// role/block/specialty controls, plus my Extra bits - pending approvals + company-id invites.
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

  // Extra (pending approvals): users waiting for a role, plus the approve call that
  // hands them one + emails their company id. Admins only - PMs get a 403 here.
  pending: () => client.get('/users/pending').then((r) => r.data),
  approve: (id, role, specialty) =>
    client.post(`/users/pending/${id}/approve`, { role, specialty }).then((r) => r.data),

  updateProfile: (payload) => client.put('/users/me/profile', payload).then((r) => r.data),
  updateSkills: (skills) => client.put('/users/me/skills', { skills }).then((r) => r.data),

  // Extra (company IDs): invite codes so a new signup joins with a role/specialty already
  // baked in, instead of everyone landing as a plain reporter
  createInvite: (role, specialty) =>
    client.post('/users/invite-codes', { role, specialty }).then((r) => r.data),
  listInvites: () => client.get('/users/invite-codes').then((r) => r.data),
}
