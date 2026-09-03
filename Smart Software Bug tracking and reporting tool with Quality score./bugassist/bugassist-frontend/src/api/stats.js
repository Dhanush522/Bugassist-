// The number-crunching endpoints. dashboard -> Essential 10 dashboard cards,
// analytics -> Desirable 3 analytics page.
import client from './client'

export const statsApi = {
  dashboard: () => client.get('/stats/dashboard').then((r) => r.data),
  analytics: () => client.get('/stats/analytics').then((r) => r.data),
}
