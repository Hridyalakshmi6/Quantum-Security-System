import { BrowserRouter, Routes, Route, NavLink, Navigate } from 'react-router-dom'
import { AuthProvider, useAuth } from './auth/AuthContext'
import { visibleNav } from './dashboard/nav'
import Health from './pages/Health'
import TypingCapture from './pages/TypingCapture'
import Enrolment from './pages/Enrolment'
import Login from './pages/Login'
import Overview from './pages/Overview'
import Alerts from './pages/Alerts'
import Users from './pages/Users'
import Audit from './pages/Audit'
import Home from './pages/Home'

function Nav() {
  const { session, logout } = useAuth()
  const links = session ? visibleNav(session.permissions) : []
  return (
    <nav className="flex h-11 items-center gap-6 bg-slate-950 px-6 text-sm text-slate-300">
      {links.map((l) => (
        <NavLink key={l.to} to={l.to} end={l.to === '/'} className="hover:text-cyan-400">{l.label}</NavLink>
      ))}
      <NavLink to="/status" className="hover:text-cyan-400">Status</NavLink>
      <NavLink to="/capture" className="hover:text-cyan-400">Typing capture</NavLink>
      <NavLink to="/enrolment" className="hover:text-cyan-400">Enrolment</NavLink>
      <span className="ml-auto flex items-center gap-3">
        {session ? (
          <>
            <span className="text-slate-400">{session.username}</span>
            <button onClick={logout} className="rounded bg-slate-700 px-2 py-1 hover:bg-slate-600">Log out</button>
          </>
        ) : (
          <NavLink to="/login" className="hover:text-cyan-400">Log in</NavLink>
        )}
      </span>
    </nav>
  )
}

function NoAccess() {
  return (
    <div className="min-h-[calc(100vh-44px)] bg-slate-900 text-white flex items-center justify-center">
      <p className="rounded-xl bg-slate-800 p-6 text-slate-300">This page is not available for your account.</p>
    </div>
  )
}

// No backend call is made for a page the user may not open, so browsing creates no denial events.
function Protected({ permission, children }) {
  const { session, can } = useAuth()
  if (!session) return <Navigate to="/login" replace />
  if (permission && !can(permission)) return <NoAccess />
  return children
}

function Landing() {
  const { session, can } = useAuth()
  if (!session) return <Navigate to="/login" replace />
  return can('DASHBOARD_VIEW') ? <Overview /> : <Home />
}

export default function App() {
  return (
    <AuthProvider>
      <BrowserRouter>
        <Nav />
        <Routes>
          <Route path="/" element={<Landing />} />
          <Route path="/alerts" element={<Protected permission="ALERT_MANAGE"><Alerts /></Protected>} />
          <Route path="/users" element={<Protected permission="USER_READ"><Users /></Protected>} />
          <Route path="/audit" element={<Protected permission="AUDIT_READ"><Audit /></Protected>} />
          <Route path="/login" element={<Login />} />
          <Route path="/status" element={<Health />} />
          <Route path="/capture" element={<TypingCapture />} />
          <Route path="/enrolment" element={<Protected><Enrolment /></Protected>} />
        </Routes>
      </BrowserRouter>
    </AuthProvider>
  )
}
