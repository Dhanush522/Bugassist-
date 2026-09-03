// Essential 3/4: projects - list them and (admin/PM) create new ones. /projects endpoints.
import client from './client'

export const projectsApi = {
  list: () => client.get('/projects').then((r) => r.data),

  create: (projectKey, name, description) =>
    client.post('/projects', { projectKey, name, description }).then((r) => r.data),
}
