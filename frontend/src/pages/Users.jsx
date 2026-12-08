import { useCallback, useEffect, useState } from 'react'
import { useAuth } from '../auth/AuthContext'

const STATUS_CLASS = {
  ACTIVE: 'text-green-400',
  RESTRICTED: 'text-red-400',
  LOCKED: 'text-orange-400',
  DISABLED: 'text-slate-500',
}

export default function Users() {
  const { get } = useAuth()
  const [users, setUsers] = useState(null)
  const [error, setError] = useState(null)

  const load = useCallback(() => {
    setError(null)
    get('/api/users').then(setUsers).catch((e) => setError(e.message))
  }, [get])

  useEffect(() => { load() }, [load])

  return (
    <div className="min-h-[calc(100vh-44px)] bg-slate-900 text-white p-8">
      <div className="mx-auto max-w-5xl">
        <div className="flex items-center justify-between">
          <h1 className="text-2xl font-bold text-cyan-400">Users</h1>
          <button onClick={load} className="rounded bg-slate-700 px-3 py-1 text-sm hover:bg-slate-600">Refresh</button>
        </div>
        {error && <p className="mt-4 rounded bg-red-900/40 p-3 text-sm text-red-300">{error}</p>}
        {users && (
          <div className="mt-6 overflow-x-auto rounded-xl bg-slate-800 shadow">
            <table className="w-full text-left text-sm">
              <thead className="text-slate-400">
                <tr>
                  <th className="p-3">ID</th><th className="p-3">Username</th><th className="p-3">Email</th>
                  <th className="p-3">Roles</th><th className="p-3">Status</th><th className="p-3">Created</th>
                </tr>
              </thead>
              <tbody>
                {users.map((u) => (
                  <tr key={u.id} className="border-t border-slate-700">
                    <td className="p-3 text-slate-400">{u.id}</td>
                    <td className="p-3 font-semibold">{u.username}</td>
                    <td className="p-3">{u.email}</td>
                    <td className="p-3">{u.roles.join(', ')}</td>
                    <td className={`p-3 font-semibold ${STATUS_CLASS[u.status] ?? ''}`}>{u.status}</td>
                    <td className="p-3 whitespace-nowrap text-slate-400">{u.createdAt.slice(0, 19)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>
    </div>
  )
}
