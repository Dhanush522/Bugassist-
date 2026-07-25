import client from './client'

export const usersApi = {
  developers: () => client.get('/users/developers').then((r) => r.data),
  all: () => client.get('/users').then((r) => r.data),
}
