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

// Essential 2: this file wires up all the routes and the role guards. RequireAuth keeps
// you out if you're not logged in, RequireRole keeps you out if your role isn't allowed.

// no logged-in user yet -> send them to /login
function RequireAuth({ children }) {
  const { user, loading } = useAuth()
  if (loading) return <Spinner />
  if (!user) return <Navigate to="/login" replace />
  return children
}

// Essential 2: role not in the allowed list -> bounce back home (this is what stops a
// reporter from opening /team or /board even if they type the url)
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
        <Route path="board" element={<RequireRole roles={['ADMIN', 'DEVELOPER', 'TESTER']}><Board /></RequireRole>} />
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
