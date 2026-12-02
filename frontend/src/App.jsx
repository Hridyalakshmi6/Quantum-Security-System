Step 4: The page, router and a feature - order guard

Move the existing status page so App.jsx can host routes:

powershell
git mv frontend / src / App.jsx frontend / src / pages / Health.jsx

If that fails because pages doesn't exist, run mkdir frontend\src\pages first.

Create the new frontend / src / App.jsx:

jsx
import { BrowserRouter, Routes, Route, NavLink } from 'react-router-dom'
import Health from './pages/Health'
import TypingCapture from './pages/TypingCapture'

export default function App() {
  return (
    <BrowserRouter>
      <nav className="flex gap-6 bg-slate-950 px-6 py-3 text-sm text-slate-300">
        <NavLink to="/" className="hover:text-cyan-400">Status</NavLink>
        <NavLink to="/capture" className="hover:text-cyan-400">Typing capture</NavLink>
      </nav>
      <Routes>
        <Route path="/" element={<Health />} />
        <Route path="/capture" element={<TypingCapture />} />
      </Routes>
    </BrowserRouter>
  )
}
