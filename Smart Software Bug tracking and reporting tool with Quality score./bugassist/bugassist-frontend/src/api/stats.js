import client from './client'

export const statsApi = {
  dashboard: () => client.get('/stats/dashboard').then((r) => r.data),
  analytics: () => client.get('/stats/analytics').then((r) => r.data),
}
