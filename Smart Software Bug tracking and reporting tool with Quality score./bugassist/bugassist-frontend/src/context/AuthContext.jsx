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

  const login = async (email, password) => {
    const data = await authApi.login(email, password)
    persist(data)
    return data.user
  }

  const register = async (name, email, password, role) => {
    const data = await authApi.register(name, email, password, role)
    persist(data)
    return data.user
  }

  const logout = () => {
    localStorage.removeItem('bugassist_token')
    localStorage.removeItem('bugassist_user')
    setUser(null)
  }

  return (
    <AuthContext.Provider value={{ user, loading, login, register, logout }}>
      {children}
    </AuthContext.Provider>
  )
}

export function useAuth() {
  const ctx = useContext(AuthContext)
  if (!ctx) throw new Error('useAuth must be used within AuthProvider')
  return ctx
}
