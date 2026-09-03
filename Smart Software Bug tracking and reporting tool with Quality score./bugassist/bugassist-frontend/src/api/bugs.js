// The big one - everything the bug lives on. Essential 5 (create/report), 8 (list for
// search), 9 (status), 10 (comments), 11 (duplicate linking), 12 (triage/quality),
// plus Optional CSV export + external tracker link. All /bugs/* endpoints.
import client from './client'

export const bugsApi = {
  list: () => client.get('/bugs').then((r) => r.data),

  get: (id) => client.get(`/bugs/${id}`).then((r) => r.data),

  // Essential 5: submit a report. Works -> the new bug; 422 -> {missingRequired, missingRecommended} (Essential 6 dialog reads that)
  create: (payload) => client.post('/bugs', payload).then((r) => r.data),

  // Essential 7: live quality score + checklist while they're still typing the form
  previewQuality: (payload) =>
    client.post('/bugs/preview/quality', payload).then((r) => r.data),

  // Essential 12: shows possible duplicates before they even submit
  previewDuplicates: (payload) =>
    client.post('/bugs/preview/duplicates', payload).then((r) => r.data),

  // Essential 12: the whole triage panel - priority, dup matches, dev suggestions
  triage: (id) => client.get(`/bugs/${id}/triage`).then((r) => r.data),

  quality: (id) => client.get(`/bugs/${id}/quality`).then((r) => r.data),

  summary: (id) => client.get(`/bugs/${id}/summary`).then((r) => r.data),

  // Essential 9: the status workflow (board drag + status dropdown both call this)
  updateStatus: (id, status) =>
    client.put(`/bugs/${id}/status`, { status }).then((r) => r.data),

  assign: (id, developerId) =>
    client.put(`/bugs/${id}/assign`, { developerId }).then((r) => r.data),

  // Essential 10: post a comment on a bug
  addComment: (id, text) =>
    client.post(`/bugs/${id}/comments`, { text }).then((r) => r.data),

  // Essential 11: admin links this bug to the original it duplicates
  markDuplicate: (id, originalBugId) =>
    client.put(`/bugs/${id}/duplicate`, { originalBugId }).then((r) => r.data),

  // Essential 11: side-by-side diff of a bug vs a suspected dup, for the duplicate-review screen
  contrast: (id, otherId) =>
    client.get(`/bugs/${id}/contrast/${otherId}`).then((r) => r.data),

  markRelated: (id, otherBugId) =>
    client.put(`/bugs/${id}/related`, { otherBugId }).then((r) => r.data),

  // Optional (stretch): stash a GitHub/GitLab issue url on the bug
  setExternalLink: (id, url) =>
    client.put(`/bugs/${id}/external-link`, { url }).then((r) => r.data),

  // Optional (stretch): CSV export button pulls the whole list as a blob
  exportCsv: () => client.get('/bugs/export.csv', { responseType: 'blob' }).then((r) => r.data),

  // Essential 6: ping the reporter for the info that's missing
  requestInfo: (id, message) =>
    client.post(`/bugs/${id}/request-info`, { message }).then((r) => r.data),

  // follow-up questions to pin down repro steps - GET grabs the next question, POST sends the answer back
  interview: (id) => client.get(`/bugs/${id}/interview`).then((r) => r.data),

  submitInterview: (id, answers) =>
    client.post(`/bugs/${id}/interview`, { answers }).then((r) => r.data),

  // Essential 5: screenshots/logs attached as evidence on a report.
  // I have to override Content-Type here: my shared axios client defaults every request to
  // application/json, and axios 1.x turns a FormData body into JSON (formDataToJSON) when the
  // content-type is json - which silently dropped the file. Setting multipart/form-data makes
  // axios pass the FormData through so the browser adds the correct boundary and the file uploads.
  uploadAttachment: (id, file) => {
    const fd = new FormData()
    fd.append('file', file)
    return client.post(`/bugs/${id}/attachments`, fd, {
      headers: { 'Content-Type': 'multipart/form-data' },
    }).then((r) => r.data)
  },

  attachmentBlob: (id, attachmentId) =>
    client.get(`/bugs/${id}/attachments/${attachmentId}`, { responseType: 'blob' }).then((r) => r.data),
}
