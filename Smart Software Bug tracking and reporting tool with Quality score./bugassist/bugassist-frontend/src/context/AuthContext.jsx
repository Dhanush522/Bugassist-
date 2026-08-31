import { createContext, useContext, useState, useEffect } from 'react'
import { authApi } from '../api/auth'

const AuthContext = createContext(null)

export function AuthProvider({ children }) {
  const [user, setUser] = useState(null)
  const [loading, setLoading] = useState(true)

  // on page load we can't just trust whatever's in localStorage - ping /auth/me to
  // check the token still works before letting the user in. if it's gone/expired,
  // clear it out so they land on the login page instead of a broken session
  useEffect(() => {
    let cancelled = false
    const token = localStorage.getItem('bugassist_token')
    const stored = localStorage.getItem('bugassist_user')
    if (!token || !stored) {
      localStorage.removeItem('bugassist_token')
      localStorage.removeItem('bugassist_user')
      setUser(null)
      setLoading(false)
      return
    }
    authApi.me()
      .then((fresh) => {
        if (cancelled) return
        localStorage.setItem('bugassist_user', JSON.stringify(fresh))
        setUser(fresh)
      })
      .catch(() => {
        if (cancelled) return
        localStorage.removeItem('bugassist_token')
        localStorage.removeItem('bugassist_user')
        setUser(null)
      })
      .finally(() => { if (!cancelled) setLoading(false) })
    return () => { cancelled = true }
  }, [])

  const persist = (data) => {
    localStorage.setItem('bugassist_token', data.token)
    localStorage.setItem('bugassist_user', JSON.stringify(data.user))
    setUser(data.user)
  }

  // only save token/user once we actually get AUTHENTICATED back - the OTP screens
  // get OTP_SENT first and shouldn't log anyone in yet
  const handle = (step) => {
    if (step?.status === 'AUTHENTICATED') persist({ token: step.token, user: step.user })
    return step
  }

  const login = async (email, password) => handle(await authApi.login(email, password))
  const register = async (name, email, password, role) => handle(await authApi.register(name, email, password, role))
  const verifyRegistration = async (email, code, companyId) => handle(await authApi.verifyRegistration(email, code, companyId))
  const verifyLogin = async (email, code) => handle(await authApi.verifyLogin(email, code))
  const resend = (email, purpose) => authApi.resend(email, purpose)
  const forgotPassword = (email) => authApi.forgotPassword(email)
  const resetPassword = async (email, code, newPassword) => handle(await authApi.resetPassword(email, code, newPassword))

  const updateUser = (u) => {
    localStorage.setItem('bugassist_user', JSON.stringify(u))
    setUser(u)
  }

  const logout = () => {
    localStorage.removeItem('bugassist_token')
    localStorage.removeItem('bugassist_user')
    setUser(null)
  }

  return (
    <AuthContext.Provider value={{ user, loading, login, register, verifyRegistration, verifyLogin, resend, forgotPassword, resetPassword, logout, updateUser }}>
      {children}
    </AuthContext.Provider>
  )
}

export function useAuth() {
  const ctx = useContext(AuthContext)
  if (!ctx) throw new Error('useAuth must be used within AuthProvider')
  return ctx
}
