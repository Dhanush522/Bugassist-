import { createContext, useContext, useState, useEffect } from 'react'
import { authApi } from '../api/auth'

const AuthContext = createContext(null)

export function AuthProvider({ children }) {
  const [user, setUser] = useState(null)
  const [loading, setLoading] = useState(true)

  // On first load, restore session from localStorage if a token exists.
  useEffect(() => {
    const token = localStorage.getItem('bugassist_token')
    const stored = localStorage.getItem('bugassist_user')
    if (token && stored) {
      try {
        setUser(JSON.parse(stored))
      } catch {
        localStorage.removeItem('bugassist_user')
      }
    }
    setLoading(false)
  }, [])

  const persist = (data) => {
    localStorage.setItem('bugassist_token', data.token)
    localStorage.setItem('bugassist_user', JSON.stringify(data.user))
    setUser(data.user)
  }

  // Persist only once a step reaches AUTHENTICATED (OTP flows return OTP_SENT first).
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
    <AuthContext.Provider value={{ user, loading, login, register, verifyRegistration, verifyLogin, resend, forgotPassword, resetPassword, updateUser, logout }}>
      {children}
    </AuthContext.Provider>
  )
}

export function useAuth() {
  const ctx = useContext(AuthContext)
  if (!ctx) throw new Error('useAuth must be used within AuthProvider')
  return ctx
}
