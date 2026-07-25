import client from './client'

export const projectsApi = {
  list: () => client.get('/projects').then((r) => r.data),

  create: (projectKey, name, description) =>
    client.post('/projects', { projectKey, name, description }).then((r) => r.data),
}
