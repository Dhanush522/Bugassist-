import axios from 'axios'

// Central Axios instance. Base URL comes from .env (VITE_API_BASE_URL).
const client = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080/api',
  headers: { 'Content-Type': 'application/json' },
})

// Attach the JWT (if present) to every outgoing request.
client.interceptors.request.use((config) => {
  const token = localStorage.getItem('bugassist_token')
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

// On 401 (expired/invalid token), clear the session and bounce to login.
client.interceptors.response.use(
  (response) => response,
  (error) => {
    if (error.response && error.response.status === 401) {
      const onLogin = window.location.pathname === '/login'
      // Don't wipe the session for a failed login attempt itself.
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

// Turn an Axios error into a readable message for the UI.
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
