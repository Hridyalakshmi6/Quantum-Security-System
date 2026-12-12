import { useCallback, useEffect, useRef, useState } from 'react'
import { useAuth } from '../auth/AuthContext'
import { PASSPHRASE, extractFeatures } from '../typing/keystrokeCapture'
import { gateHint, progressPercent, statusLabel, classifyAttempt, PRACTICE_ATTEMPTS } from '../typing/enrolment'

export default function Enrolment() {
  const { get, post } = useAuth()
  const events = useRef([])
  const inputRef = useRef(null)
  const [status, setStatus] = useState(null)
  const [message, setMessage] = useState('Type the phrase and press Enter.')
  const [busy, setBusy] = useState(false)
  const [practiceCount, setPracticeCount] = useState(0)
  const [password, setPassword] = useState('')

  const load = useCallback(() => {
    get('/api/enrolment/status').then(setStatus).catch((e) => setMessage(e.message))
  }, [get])

  useEffect(() => { load() }, [load])

  const finish = async () => {
    const result = extractFeatures(events.current)
    events.current = []
    inputRef.current.value = ''
    if (!result.ok) {
      setMessage(`Rejected: ${result.reason}. Retype the phrase.`)
      return
    }
    const attempt = classifyAttempt(practiceCount)
    if (attempt.practice) {
      setPracticeCount(attempt.attempt)
      setMessage(`${attempt.label} — practice only, not sent yet.`)
      return
    }
    setBusy(true)
    try {
      const next = await post('/api/enrolment/samples', { features: result.features })
      setStatus(next)
      setMessage(`Sample ${next.sampleCount} of ${next.target} stored.`)
    } catch (e) {
      setMessage(e.message)
    } finally {
      setBusy(false)
    }
  }

  const record = (type) => (e) => {
    events.current.push({
      type, key: e.key, code: e.code, t: e.nativeEvent.timeStamp,
      repeat: e.repeat, shift: e.shiftKey,
    })
    if (type === 'up' && e.key === 'Enter') finish()
  }

  const train = async () => {
    if (!password) {
      setMessage('Enter your account password to retrain.')
      return
    }
    setBusy(true)
    setMessage('Training your model...')
    try {
      const next = await post('/api/enrolment/train', { password })
      setStatus(next)
      setMessage('Model trained and active.')
    } catch (e) {
      setMessage(e.message)
      load()
    } finally {
      setPassword('')
      setBusy(false)
    }
  }

  const sampleCount = status?.sampleCount ?? 0
  const pct = progressPercent(sampleCount, status?.target)
  const hint = gateHint({
    sampleCount, otherEnrolledUsers: status?.otherEnrolledUsers ?? 0, blockedReason: status?.blockedReason,
  })

  return (
    <div className="min-h-[calc(100vh-44px)] bg-slate-900 text-white flex items-start justify-center p-8">
      <div className="w-[32rem] rounded-xl bg-slate-800 p-8 shadow-lg">
        <h1 className="text-xl font-bold text-cyan-400">Enrol your typing rhythm</h1>
        <p className="mt-2 text-sm text-slate-400">
          Type the phrase 40 to 60 times. The first {PRACTICE_ATTEMPTS} accepted attempts are practice
          and are not counted. Only the 21 timing numbers per sample are stored, never the text.
          Your model is trained against other enrolled users&apos; samples as impostors.
        </p>
        <p className="mt-4 font-mono text-2xl tracking-widest text-center">{PASSPHRASE}</p>
        <input
          ref={inputRef}
          autoComplete="off" autoCorrect="off" spellCheck={false}
          disabled={busy}
          onKeyDown={record('down')}
          onKeyUp={record('up')}
          className="mt-4 w-full rounded bg-slate-700 px-3 py-2 font-mono outline-none focus:ring-2 focus:ring-cyan-500"
          placeholder="type here"
        />
        <p className="mt-3 min-h-[1.25rem] text-sm text-slate-300">{message}</p>

        <div className="mt-3 h-2 rounded bg-slate-700">
          <div className="h-2 rounded bg-cyan-500" style={{ width: `${pct}%` }} />
        </div>
        <div className="mt-1 flex justify-between text-xs text-slate-400">
          <span>{sampleCount} / {status?.target ?? 40} samples</span>
          <span>Status: <strong className="text-slate-200">{statusLabel(status?.status)}</strong></span>
        </div>
        {practiceCount < PRACTICE_ATTEMPTS && (
          <p className="mt-1 text-xs text-amber-300">
            practice {practiceCount}/{PRACTICE_ATTEMPTS} — these attempts are not sent to the server.
          </p>
        )}

        <div className="mt-4 rounded bg-slate-900/60 p-3 text-xs text-slate-300">
          <p>Other enrolled users (impostors): {status?.otherEnrolledUsers ?? 0} / {status?.minimumImpostorUsers ?? 3}</p>
          <p className="mt-1">{hint}</p>
          {status?.threshold != null && (
            <p className="mt-1">Model threshold: {Number(status.threshold).toFixed(3)}</p>
          )}
          {status?.trainedAt && <p className="mt-1">Trained: {status.trainedAt.slice(0, 19)}</p>}
        </div>

        <label htmlFor="train-password" className="mt-4 block text-xs text-slate-400">
          Account password (required to retrain)
        </label>
        <input
          id="train-password"
          type="password"
          autoComplete="current-password"
          value={password}
          onChange={(e) => setPassword(e.target.value)}
          disabled={busy}
          className="mt-1 w-full rounded bg-slate-700 px-3 py-2 text-sm outline-none focus:ring-2 focus:ring-cyan-500"
          placeholder="account password"
        />
        <button
          onClick={train}
          disabled={busy || !status?.canTrain}
          className="mt-2 w-full rounded bg-cyan-600 px-4 py-2 text-sm font-semibold hover:bg-cyan-500 disabled:cursor-not-allowed disabled:bg-slate-600 disabled:text-slate-400"
        >
          Train my model
        </button>
        <p className="mt-3 text-xs text-slate-500">
          Demo accounts still use the labelled CMU stand-in model until real enrolment is trained.
        </p>
      </div>
    </div>
  )
}
