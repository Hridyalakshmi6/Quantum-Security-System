import { BrowserRouter, Routes, Route, NavLink, Navigate } from 'react-router-dom'
import { AuthProvider, useAuth } from './auth/AuthContext'
import Health from './pages/Health'
import TypingCapture from './pages/TypingCapture'
import Login from './pages/Login'
import Overview from './pages/Overview'
import Alerts from './pages/Alerts'

function Nav() {
  const { session, logout } = useAuth()
  return (
    <nav className="flex h-11 items-center gap-6 bg-slate-950 px-6 text-sm text-slate-300">
      {session && <NavLink to="/" end className="hover:text-cyan-400">Overview</NavLink>}
      {session && <NavLink to="/alerts" className="hover:text-cyan-400">Alerts</NavLink>}
      <NavLink to="/status" className="hover:text-cyan-400">Status</NavLink>
      <NavLink to="/capture" className="hover:text-cyan-400">Typing capture</NavLink>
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

function Protected({ children }) {
  const { session } = useAuth()
  return session ? children : <Navigate to="/login" replace />
}

export default function App() {
  return (
    <AuthProvider>
      <BrowserRouter>
        <Nav />
        <Routes>
          <Route path="/" element={<Protected><Overview /></Protected>} />
          <Route path="/alerts" element={<Protected><Alerts /></Protected>} />
          <Route path="/login" element={<Login />} />
          <Route path="/status" element={<Health />} />
          <Route path="/capture" element={<TypingCapture />} />
        </Routes>
      </BrowserRouter>
    </AuthProvider>
  )
}
