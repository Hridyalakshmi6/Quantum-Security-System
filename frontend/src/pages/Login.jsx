import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { useAuth } from '../auth/AuthContext'

export default function Login() {
  const { login } = useAuth()
  const navigate = useNavigate()
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState(null)
  const [busy, setBusy] = useState(false)

  const submit = async (e) => {
    e.preventDefault()
    setBusy(true)
    setError(null)
    try {
      await login(username, password)
      navigate('/', { replace: true })
    } catch (err) {
      setError(err.message)
    } finally {
      setBusy(false)
    }
  }

  return (
    <div className="min-h-[calc(100vh-44px)] bg-slate-900 text-white flex items-center justify-center">
      <form onSubmit={submit} className="w-96 rounded-xl bg-slate-800 p-8 shadow-lg">
        <h1 className="text-xl font-bold text-cyan-400">Administrator login</h1>
        <label className="mt-4 block text-sm text-slate-300">Username
          <input value={username} onChange={(e) => setUsername(e.target.value)} autoComplete="username"
            className="mt-1 w-full rounded bg-slate-700 px-3 py-2 outline-none focus:ring-2 focus:ring-cyan-500" />
        </label>
        <label className="mt-3 block text-sm text-slate-300">Password
          <input type="password" value={password} onChange={(e) => setPassword(e.target.value)}
            autoComplete="current-password"
            className="mt-1 w-full rounded bg-slate-700 px-3 py-2 outline-none focus:ring-2 focus:ring-cyan-500" />
        </label>
        {error && <p className="mt-3 text-sm text-red-400">{error}</p>}
        <button type="submit" disabled={busy || !username || !password}
          className="mt-5 w-full rounded bg-cyan-600 py-2 text-sm font-semibold hover:bg-cyan-500 disabled:opacity-50">
          {busy ? 'Signing in...' : 'Sign in'}
        </button>
      </form>
    </div>
  )
}
