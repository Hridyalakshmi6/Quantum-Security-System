import { useCallback, useEffect, useState } from 'react'
import { Bar, BarChart, CartesianGrid, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'
import { useAuth } from '../auth/AuthContext'
import { CARDS, toChartData } from '../dashboard/stats'

export default function Overview() {
  const { get } = useAuth()
  const [stats, setStats] = useState(null)
  const [error, setError] = useState(null)

  const load = useCallback(() => {
    setError(null)
    get('/api/admin/dashboard').then(setStats).catch((e) => setError(e.message))
  }, [get])

  useEffect(() => { load() }, [load])

  return (
    <div className="min-h-[calc(100vh-44px)] bg-slate-900 text-white p-8">
      <div className="mx-auto max-w-4xl">
        <div className="flex items-center justify-between">
          <h1 className="text-2xl font-bold text-cyan-400">Overview</h1>
          <button onClick={load} className="rounded bg-slate-700 px-3 py-1 text-sm hover:bg-slate-600">Refresh</button>
        </div>
        {error && <p className="mt-4 rounded bg-red-900/40 p-3 text-sm text-red-300">{error}</p>}
        {stats && (
          <>
            <div className="mt-6 grid grid-cols-2 gap-4 md:grid-cols-3">
              {CARDS.map((c) => (
                <div key={c.key} className="rounded-xl bg-slate-800 p-4 shadow">
                  <div className="text-3xl font-bold">{stats[c.key]}</div>
                  <div className="mt-1 text-sm text-slate-400">{c.label}</div>
                </div>
              ))}
            </div>
            <div className="mt-8 rounded-xl bg-slate-800 p-4 shadow">
              <h2 className="mb-2 text-sm font-semibold text-slate-300">Activity, last {stats.windowHours} hours</h2>
              <ResponsiveContainer width="100%" height={260}>
                <BarChart data={toChartData(stats)}>
                  <CartesianGrid strokeDasharray="3 3" stroke="#334155" />
                  <XAxis dataKey="name" stroke="#94a3b8" tick={{ fontSize: 12 }} />
                  <YAxis allowDecimals={false} stroke="#94a3b8" />
                  <Tooltip contentStyle={{ background: '#0f172a', border: '1px solid #334155' }} />
                  <Bar dataKey="count" fill="#06b6d4" />
                </BarChart>
              </ResponsiveContainer>
              <p className="mt-2 text-xs text-slate-500">
                Impostor, host and network counts stay at 0 until those modules feed events into the
                system (integration phase). A zero there is not an all-clear.
              </p>
            </div>
          </>
        )}
      </div>
    </div>
  )
}
