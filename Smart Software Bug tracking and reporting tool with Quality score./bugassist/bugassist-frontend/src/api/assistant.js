// Desirable 1: the AI helper. help() = the chat box, reportInterview() = the guided
// report that interviews the user and drafts the form. Talks to Ollama on the backend.
import client from './client'

export const assistantApi = {
  // gives back { answer, aiGenerated } - aiGenerated is false when Ollama was off and it used my rule-based answer instead
  help: (question) => client.post('/assistant/help', { question }).then((r) => r.data),

  // messages = the chat so far: [{role:'user'|'assistant', content}]
  // gives back { aiAvailable, ready, question, draft }
  reportInterview: (messages) =>
    client.post('/assistant/report-interview', { messages }).then((r) => r.data),
}
