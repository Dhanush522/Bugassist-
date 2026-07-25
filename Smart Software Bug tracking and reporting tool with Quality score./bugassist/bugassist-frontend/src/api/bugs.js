import client from './client'

export const bugsApi = {
  list: () => client.get('/bugs').then((r) => r.data),

  get: (id) => client.get(`/bugs/${id}`).then((r) => r.data),

  // Returns the created bug, OR throws with a 422 payload {missingRequired, missingRecommended}
  create: (payload) => client.post('/bugs', payload).then((r) => r.data),

  previewQuality: (payload) =>
    client.post('/bugs/preview/quality', payload).then((r) => r.data),

  quality: (id) => client.get(`/bugs/${id}/quality`).then((r) => r.data),

  priority: (id) => client.get(`/bugs/${id}/priority`).then((r) => r.data),

  updateStatus: (id, status) =>
    client.put(`/bugs/${id}/status`, { status }).then((r) => r.data),

  assign: (id, developerId) =>
    client.put(`/bugs/${id}/assign`, { developerId }).then((r) => r.data),

  addComment: (id, text) =>
    client.post(`/bugs/${id}/comments`, { text }).then((r) => r.data),
}
