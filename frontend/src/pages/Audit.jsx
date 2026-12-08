import { useCallback, useEffect, useState } from 'react'
import { useAuth } from '../auth/AuthContext'

export default function Audit() {
  const { get } = useAuth()
  const [rows, setRows] = useState(null)
  const [error, setError] = useState(null)
  const [filter, setFilter] = useState('')

  const load = useCallback(() => {
    setError(null)
    get('/api/admin/audit').then(setRows).catch((e) => setError(e.message))
  }, [get])

  useEffect(() => { load() }, [load])

  const shown = rows ? rows.filter((r) => r.action.toLowerCase().includes(filter.trim().toLowerCase())) : []

  return (
    <div className="min-h-[calc(100vh-44px)] bg-slate-900 text-white p-8">
      <div className="mx-auto max-w-6xl">
        <div className="flex items-center justify-between gap-4">
          <h1 className="text-2xl font-bold text-cyan-400">Audit log</h1>
          <div className="flex items-center gap-2">
            <input value={filter} onChange={(e) => setFilter(e.target.value)} placeholder="Filter by action"
              className="rounded bg-slate-700 px-3 py-1 text-sm outline-none focus:ring-2 focus:ring-cyan-500" />
            <button onClick={load} className="rounded bg-slate-700 px-3 py-1 text-sm hover:bg-slate-600">Refresh</button>
          </div>
        </div>
        <p className="mt-2 text-xs text-slate-500">Newest 200 entries. The audit log is append-only: the database refuses edits and deletes.</p>
        {error && <p className="mt-4 rounded bg-red-900/40 p-3 text-sm text-red-300">{error}</p>}
        {rows && (
          <div className="mt-4 overflow-x-auto rounded-xl bg-slate-800 shadow">
            <table className="w-full text-left text-sm">
              <thead className="text-slate-400">
                <tr>
                  <th className="p-3">Time</th><th className="p-3">Actor</th><th className="p-3">Action</th>
                  <th className="p-3">Target</th><th className="p-3">Details</th>
                </tr>
              </thead>
              <tbody>
                {shown.map((r) => (
                  <tr key={r.id} className="border-t border-slate-700">
                    <td className="p-3 whitespace-nowrap text-slate-400">{r.createdAt.slice(0, 19)}</td>
                    <td className="p-3">{r.actor ?? '-'}</td>
                    <td className="p-3 font-semibold">{r.action}</td>
                    <td className="p-3 text-slate-300">{r.targetType ? `${r.targetType} ${r.targetId ?? ''}` : '-'}</td>
                    <td className="max-w-xs truncate p-3 font-mono text-xs text-slate-400" title={r.details}>{r.details}</td>
                  </tr>
                ))}
                {shown.length === 0 && (
                  <tr><td colSpan="5" className="p-3 text-slate-400">No matching entries.</td></tr>
                )}
              </tbody>
            </table>
          </div>
        )}
      </div>
    </div>
  )
}
