import React from 'react'
import ReactDOM from 'react-dom/client'
import { BrowserRouter, Routes, Route, Navigate } from 'react-router-dom'
import { AuthProvider, useAuth } from './context/AuthContext'
import { ToastProvider } from './context/ToastContext'
import Layout from './components/Layout'
import { Spinner } from './components/ui'
import Login from './pages/Login'
import Dashboard from './pages/Dashboard'
import BugList from './pages/BugList'
import Board from './pages/Board'
import ReportForm from './pages/ReportForm'
import Projects from './pages/Projects'
import Team from './pages/Team'
import Analytics from './pages/Analytics'
import Profile from './pages/Profile'
import './styles/app.css'

// redirects to /login if there's no logged-in user yet
function RequireAuth({ children }) {
  const { user, loading } = useAuth()
  if (loading) return <Spinner />
  if (!user) return <Navigate to="/login" replace />
  return children
}

// bounces back to home if the current user's role isn't in the allowed list
function RequireRole({ roles, children }) {
  const { user } = useAuth()
  if (!roles.includes(user.role)) return <Navigate to="/" replace />
  return children
}

function App() {
  const { user, loading } = useAuth()
  if (loading) return <Spinner />

  return (
    <Routes>
      <Route path="/login" element={user ? <Navigate to="/" replace /> : <Login />} />
      <Route path="/" element={<RequireAuth><Layout /></RequireAuth>}>
        <Route index element={<Dashboard />} />
        <Route path="bugs" element={<BugList />} />
        <Route path="board" element={<RequireRole roles={['ADMIN', 'PROJECT_MANAGER', 'DEVELOPER', 'TESTER']}><Board /></RequireRole>} />
        <Route path="report" element={<ReportForm />} />
        <Route path="projects" element={<RequireRole roles={['ADMIN', 'PROJECT_MANAGER']}><Projects /></RequireRole>} />
        <Route path="team" element={<RequireRole roles={['ADMIN', 'PROJECT_MANAGER']}><Team /></RequireRole>} />
        <Route path="analytics" element={<RequireRole roles={['ADMIN', 'PROJECT_MANAGER', 'DEVELOPER']}><Analytics /></RequireRole>} />
        <Route path="profile" element={<Profile />} />
      </Route>
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  )
}

ReactDOM.createRoot(document.getElementById('root')).render(
  <React.StrictMode>
    <BrowserRouter>
      <AuthProvider>
        <ToastProvider>
          <App />
        </ToastProvider>
      </AuthProvider>
    </BrowserRouter>
  </React.StrictMode>
)
