import { useAuth } from '../auth/AuthContext'

export default function Home() {
  const { session } = useAuth()
  return (
    <div className="min-h-[calc(100vh-44px)] bg-slate-900 text-white flex items-center justify-center">
      <div className="w-[28rem] rounded-xl bg-slate-800 p-8 shadow-lg">
        <h1 className="text-xl font-bold text-cyan-400">Signed in as {session.username}</h1>
        <p className="mt-2 text-sm text-slate-400">Roles: {session.roles.join(', ') || 'none'}</p>
        <p className="mt-4 text-sm text-slate-300">
          Your account has no administrator pages. Your access to shared resources is managed by an administrator.
        </p>
      </div>
    </div>
  )
}
