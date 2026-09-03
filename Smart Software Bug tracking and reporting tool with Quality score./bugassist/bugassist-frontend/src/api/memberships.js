// Essential 3/4 + Extra: who's on which project. Admin files add/remove requests, the
// user confirms them, and the confirmations turn up in the notifications bell.
import client from './client'

export const membershipsApi = {
  // admin adds/removes someone from a project - this only files the request, the user still has to confirm it
  requestChange: (projectId, userId, action) =>
    client.post(`/projects/${projectId}/membership`, { userId, action }).then((r) => r.data),

  // members list + pending/past requests for one project, shown on the admin side
  projectMembership: (projectId) =>
    client.get(`/projects/${projectId}/membership`).then((r) => r.data),

  // the logged-in user's own pending requests, newest first (shows up as a notification)
  myRequests: () => client.get('/me/membership-requests').then((r) => r.data),

  confirm: (id) => client.post(`/membership-requests/${id}/confirm`).then((r) => r.data),
  decline: (id) => client.post(`/membership-requests/${id}/decline`).then((r) => r.data),
}
