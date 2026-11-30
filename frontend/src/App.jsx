import { useEffect, useState } from 'react'

const API = 'http://localhost:8081'

export default function App() {
  const [health, setHealth] = useState(null)
  const [error, setError] = useState(null)

  useEffect(() => {
    fetch(`${API}/api/health`)
      .then((r) => {
        if (!r.ok) throw new Error(`HTTP ${r.status}`)
        return r.json()
      })
      .then(setHealth)
      .catch((e) => setError(e.message))
  }, [])

  const mlUp = health?.mlService?.status === 'UP'

  return (
    <div className="min-h-screen bg-slate-900 text-white flex items-center justify-center">
      <div className="rounded-xl bg-slate-800 p-8 shadow-lg w-96">
        <h1 className="text-2xl font-bold text-cyan-400">Quantum Security System</h1>
        <ul className="mt-4 space-y-2 text-slate-300">
          <li>Frontend: <span className="text-green-400">UP</span></li>
          <li>Backend: <span className={health ? 'text-green-400' : 'text-red-400'}>
            {health ? health.backend : error ?? 'checking...'}</span></li>
          <li>ML service: <span className={mlUp ? 'text-green-400' : 'text-red-400'}>
            {health ? (mlUp ? 'UP' : 'DOWN') : '...'}</span></li>
        </ul>
      </div>
    </div>
  )
}