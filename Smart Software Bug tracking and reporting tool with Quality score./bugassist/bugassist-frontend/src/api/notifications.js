// Extra: feeds the notifications bell in the top bar. /notifications endpoints.
import client from './client'

export const notificationsApi = {
  // the in-app notifications, newest first
  list: () => client.get('/notifications').then((r) => r.data),

  // just the unread count for the bell badge
  unreadCount: () => client.get('/notifications/unread-count').then((r) => r.data.count),

  // mark everything read - called when the bell dropdown opens
  readAll: () => client.post('/notifications/read-all').then((r) => r.data),
}
