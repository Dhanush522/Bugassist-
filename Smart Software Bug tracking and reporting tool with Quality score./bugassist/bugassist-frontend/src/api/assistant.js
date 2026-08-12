import client from './client'

export const assistantApi = {
  // { answer, aiGenerated } — grounded rule-based helper for writing better reports
  help: (question) => client.post('/assistant/help', { question }).then((r) => r.data),
}
