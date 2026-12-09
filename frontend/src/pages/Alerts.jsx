import { useCallback, useEffect, useState } from 'react'
import { useAuth } from '../auth/AuthContext'
import { LEVEL_CLASS, canRestore } from '../dashboard/alerts'

export default function Alerts() {
  const { get, post } = useAuth()
  const [alerts, setAlerts] = useState(null)
  const [error, setError] = useState(null)
  const [notice, setNotice] = useState(null)

  const load = useCallback(() => {
    get('/api/admin/alerts').then(setAlerts).catch((e) => setError(e.message))
  }, [get])

  useEffect(() => { load() }, [load])

  const restore = async (a) => {
    if (!window.confirm(`Restore access for ${a.username}? They will have to log in again.`)) return
    setError(null)
    setNotice(null)
    try {
      await post(`/api/admin/users/${a.userId}/restore`)
      setNotice(`Restored ${a.username}.`)
      load()
    } catch (e) {
      setError(e.message)
    }
  }

  return (
    <div className="min-h-[calc(100vh-44px)] bg-slate-900 text-white p-8">
      <div className="mx-auto max-w-5xl">
        <div className="flex items-center justify-between">
          <h1 className="text-2xl font-bold text-cyan-400">Alerts</h1>
          <button onClick={() => { setNotice(null); setError(null); load() }}
            className="rounded bg-slate-700 px-3 py-1 text-sm hover:bg-slate-600">Refresh</button>
        </div>
        {error && <p className="mt-4 rounded bg-red-900/40 p-3 text-sm text-red-300">{error}</p>}
        {notice && <p className="mt-4 rounded bg-green-900/40 p-3 text-sm text-green-300">{notice}</p>}
        {alerts && alerts.length === 0 && <p className="mt-6 text-slate-400">No alerts.</p>}
        {alerts && alerts.length > 0 && (
          <div className="mt-6 overflow-x-auto rounded-xl bg-slate-800 shadow">
            <table className="w-full text-left text-sm">
              <thead className="text-slate-400">
                <tr>
                  <th className="p-3">Time</th><th className="p-3">User</th><th className="p-3">Level</th>
                  <th className="p-3">Score</th><th className="p-3">Status</th><th className="p-3">Account</th>
                  <th className="p-3"></th>
                </tr>
              </thead>
              <tbody>
                {alerts.map((a) => (
                  <tr key={a.id} className="border-t border-slate-700">
                    <td className="p-3 whitespace-nowrap text-slate-400">{a.createdAt.slice(0, 19)}</td>
                    <td className="p-3">{a.username}</td>
                    <td className={`p-3 font-semibold ${LEVEL_CLASS[a.level] ?? ''}`}>{a.level}</td>
                    <td className="p-3">{Number(a.riskScore).toFixed(1)}</td>
                    <td className="p-3">{a.status}</td>
                    <td className="p-3">{a.userStatus}</td>
                    <td className="p-3 text-right">
                      {canRestore(a) && (
                        <button onClick={() => restore(a)}
                          className="rounded bg-cyan-600 px-3 py-1 font-semibold hover:bg-cyan-500">Restore</button>
                      )}
                    </td>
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
