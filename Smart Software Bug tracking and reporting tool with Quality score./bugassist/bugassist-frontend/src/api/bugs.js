import client from './client'

export const bugsApi = {
  list: () => client.get('/bugs').then((r) => r.data),

  get: (id) => client.get(`/bugs/${id}`).then((r) => r.data),

  // Returns the created bug, OR throws with a 422 payload {missingRequired, missingRecommended}
  create: (payload) => client.post('/bugs', payload).then((r) => r.data),

  previewQuality: (payload) =>
    client.post('/bugs/preview/quality', payload).then((r) => r.data),

  previewDuplicates: (payload) =>
    client.post('/bugs/preview/duplicates', payload).then((r) => r.data),

  triage: (id) => client.get(`/bugs/${id}/triage`).then((r) => r.data),

  quality: (id) => client.get(`/bugs/${id}/quality`).then((r) => r.data),

  priority: (id) => client.get(`/bugs/${id}/priority`).then((r) => r.data),

  // --- contrastive duplicate triage ---
  contrast: (id, otherId) =>
    client.get(`/bugs/${id}/contrast/${otherId}`).then((r) => r.data),

  updateStatus: (id, status) =>
    client.put(`/bugs/${id}/status`, { status }).then((r) => r.data),

  assign: (id, developerId) =>
    client.put(`/bugs/${id}/assign`, { developerId }).then((r) => r.data),

  addComment: (id, text) =>
    client.post(`/bugs/${id}/comments`, { text }).then((r) => r.data),

  markDuplicate: (id, originalBugId) =>
    client.put(`/bugs/${id}/duplicate`, { originalBugId }).then((r) => r.data),

  markRelated: (id, otherBugId) =>
    client.put(`/bugs/${id}/related`, { otherBugId }).then((r) => r.data),

  requestInfo: (id, message) =>
    client.post(`/bugs/${id}/request-info`, { message }).then((r) => r.data),

  // --- adaptive reproducibility interview ---
  interview: (id) => client.get(`/bugs/${id}/interview`).then((r) => r.data),

  submitInterview: (id, answers) =>
    client.post(`/bugs/${id}/interview`, { answers }).then((r) => r.data),

  // --- file evidence (screenshots / attachments) ---
  // Content-Type undefined lets the browser set multipart/form-data + boundary.
  uploadAttachment: (id, file) => {
    const fd = new FormData()
    fd.append('file', file)
    return client.post(`/bugs/${id}/attachments`, fd, { headers: { 'Content-Type': undefined } }).then((r) => r.data)
  },

  attachmentBlob: (id, attachmentId) =>
    client.get(`/bugs/${id}/attachments/${attachmentId}`, { responseType: 'blob' }).then((r) => r.data),
}
