import { createContext, useCallback, useContext, useMemo, useState } from 'react'

export const API = 'http://localhost:8081'
const AuthContext = createContext(null)

export function AuthProvider({ children }) {
  // Token is kept in memory only: a page refresh logs the user out.
  const [session, setSession] = useState(null) // { token, username, roles, permissions }

  const login = useCallback(async (username, password) => {
    const r = await fetch(`${API}/api/auth/login`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ username, password }),
    })
    if (!r.ok) {
      throw new Error(r.status === 401 ? 'Invalid credentials' : `Login failed (HTTP ${r.status})`)
    }
    const d = await r.json()
    // Permissions only decide which links are shown. The server enforces every request.
    let permissions = []
    try {
      const m = await fetch(`${API}/api/auth/me`, { headers: { Authorization: `Bearer ${d.token}` } })
      if (m.ok) permissions = (await m.json()).permissions ?? []
    } catch {
      // no links shown if this fails; the server still protects everything
    }
    setSession({ token: d.token, username: d.username, roles: d.roles, permissions })
  }, [])

  const logout = useCallback(async () => {
    if (session) {
      try {
        await fetch(`${API}/api/auth/logout`, {
          method: 'POST',
          headers: { Authorization: `Bearer ${session.token}` },
        })
      } catch {
        // the session is dropped locally either way
      }
    }
    setSession(null)
  }, [session])

  const get = useCallback(async (path) => {
    const r = await fetch(`${API}${path}`, { headers: { Authorization: `Bearer ${session.token}` } })
    if (r.status === 401) {
      setSession(null)
      throw new Error('Session expired. Please log in again.')
    }
    if (r.status === 403) throw new Error('Your account does not have permission to view this.')
    if (!r.ok) throw new Error(`Request failed (HTTP ${r.status})`)
    return r.json()
  }, [session])

  const post = useCallback(async (path, body) => {
    const headers = { Authorization: `Bearer ${session.token}` }
    if (body !== undefined) headers['Content-Type'] = 'application/json'
    const r = await fetch(`${API}${path}`, {
      method: 'POST',
      headers,
      body: body === undefined ? undefined : JSON.stringify(body),
    })
    if (r.status === 401) {
      setSession(null)
      throw new Error('Session expired. Please log in again.')
    }
    if (r.status === 403) {
      let msg = 'Your account does not have permission to do this.'
      try {
        const d = await r.json()
        if (d.error && d.error !== 'forbidden') msg = d.error
      } catch {
        // keep the default message
      }
      throw new Error(msg)
    }
    if (!r.ok) {
      let msg = `Request failed (HTTP ${r.status})`
      try {
        const d = await r.json()
        if (d.error) msg = d.error
      } catch {
        // keep the default message
      }
      throw new Error(msg)
    }
    return r.json()
  }, [session])

  const can = useCallback((permission) => !!session && session.permissions.includes(permission), [session])

  const value = useMemo(() => ({ session, login, logout, get, post, can }),
    [session, login, logout, get, post, can])
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

export function useAuth() {
  return useContext(AuthContext)
}
