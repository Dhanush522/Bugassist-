import client from './client'

export const assistantApi = {
  // returns { answer, aiGenerated } - aiGenerated is false when it fell back to the rule-based answer
  help: (question) => client.post('/assistant/help', { question }).then((r) => r.data),

  // messages is the chat so far: [{role:'user'|'assistant', content}]
  // returns { aiAvailable, ready, question, draft }
  reportInterview: (messages) =>
    client.post('/assistant/report-interview', { messages }).then((r) => r.data),
}
