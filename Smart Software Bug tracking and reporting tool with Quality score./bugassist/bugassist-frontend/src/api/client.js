import axios from 'axios'

// shared axios instance so every api/*.js file hits the same base URL + auth header
// base URL is set in .env as VITE_API_BASE_URL, falls back to local backend for dev
const client = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080/api',
  headers: { 'Content-Type': 'application/json' },
})

// stick the JWT on every request if we have one
client.interceptors.request.use((config) => {
  const token = localStorage.getItem('bugassist_token')
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

// token expired or got rejected -> wipe local session and send them back to login
client.interceptors.response.use(
  (response) => response,
  (error) => {
    if (error.response && error.response.status === 401) {
      const onLogin = window.location.pathname === '/login'
      // a bad login attempt also comes back as 401, don't nuke the session for that
      if (!onLogin) {
        localStorage.removeItem('bugassist_token')
        localStorage.removeItem('bugassist_user')
        if (window.location.pathname !== '/login') {
          window.location.assign('/login')
        }
      }
    }
    return Promise.reject(error)
  }
)

// pulls a human-readable message out of an axios error so components don't have to dig into err.response
export function apiError(err, fallback = 'Something went wrong. Please try again.') {
  const data = err?.response?.data
  if (data?.message) return data.message
  if (data?.details && typeof data.details === 'object') {
    const first = Object.values(data.details)[0]
    if (first) return first
  }
  if (err?.message) return err.message
  return fallback
}

export default client
