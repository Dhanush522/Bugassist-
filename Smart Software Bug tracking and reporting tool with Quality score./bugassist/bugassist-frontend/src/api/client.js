// Essential 1/2: the axios setup all my api/*.js files share - sticks the JWT on
// every request and kicks you to /login when the token dies (login + role guards need this)
import axios from 'axios'

// one axios instance so every api file hits the same base url + auth header
// base url comes from .env (VITE_API_BASE_URL), otherwise just my local backend while developing
const client = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080/api',
  headers: { 'Content-Type': 'application/json' },
})

// if I've got a token, stick it on every request
client.interceptors.request.use((config) => {
  const token = localStorage.getItem('bugassist_token')
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

// token expired / rejected -> wipe the session and bounce back to login
client.interceptors.response.use(
  (response) => response,
  (error) => {
    if (error.response && error.response.status === 401) {
      const onLogin = window.location.pathname === '/login'
      // a wrong password is also a 401 - don't nuke the session just for that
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

// digs a readable message out of an axios error so my components don't have to poke at err.response themselves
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
