import client from './client'

export const assistantApi = {
  // { answer, aiGenerated }
  help: (question) => client.post('/assistant/help', { question }).then((r) => r.data),

  // { aiAvailable, ready, question, draft } — messages: [{role:'user'|'assistant', content}]
  reportInterview: (messages) =>
    client.post('/assistant/report-interview', { messages }).then((r) => r.data),
}
