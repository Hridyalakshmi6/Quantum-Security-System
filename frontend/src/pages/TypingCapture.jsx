import { useRef, useState } from 'react'
import { PASSPHRASE, FEATURE_NAMES, extractFeatures } from '../typing/keystrokeCapture'

const TARGET = 30

export default function TypingCapture() {
  const events = useRef([])
  const inputRef = useRef(null)
  const [samples, setSamples] = useState([])
  const [message, setMessage] = useState('Type the phrase and press Enter.')

  const finish = () => {
    const result = extractFeatures(events.current)
    events.current = []
    inputRef.current.value = ''
    if (result.ok) {
      setSamples((s) => [...s, result.features])
      setMessage('Accepted.')
    } else {
      setMessage(`Rejected: ${result.reason}. Retype the phrase.`)
    }
  }

  const record = (type) => (e) => {
    events.current.push({
      type, key: e.key, code: e.code, t: e.nativeEvent.timeStamp,
      repeat: e.repeat, shift: e.shiftKey,
    })
    if (type === 'up' && e.key === 'Enter') finish()
  }

  const download = () => {
    const payload = {
      source: 'browser', captured_at: new Date().toISOString(),
      user_agent: navigator.userAgent, feature_names: FEATURE_NAMES, samples,
    }
    const url = URL.createObjectURL(new Blob([JSON.stringify(payload, null, 2)], { type: 'application/json' }))
    const a = document.createElement('a')
    a.href = url
    a.download = 'browser_samples.json'
    a.click()
    URL.revokeObjectURL(url)
  }

  const done = samples.length >= TARGET
  return (
    <div className="min-h-screen bg-slate-900 text-white flex items-center justify-center">
      <div className="w-[28rem] rounded-xl bg-slate-800 p-8 shadow-lg">
        <h1 className="text-xl font-bold text-cyan-400">Typing capture</h1>
        <p className="mt-2 text-sm text-slate-400">
          Demo phrase (not a password). Hold Shift for the capital R. Only 21 timing numbers are
          kept, never the text.
        </p>
        <p className="mt-4 font-mono text-2xl tracking-widest text-center">{PASSPHRASE}</p>
        <input
          ref={inputRef}
          autoComplete="off" autoCorrect="off" spellCheck={false}
          disabled={done}
          onKeyDown={record('down')}
          onKeyUp={record('up')}
          className="mt-4 w-full rounded bg-slate-700 px-3 py-2 font-mono outline-none focus:ring-2 focus:ring-cyan-500"
          placeholder="type here"
        />
        <p className="mt-3 text-sm text-slate-300">{message}</p>
        <div className="mt-3 h-2 rounded bg-slate-700">
          <div className="h-2 rounded bg-cyan-500" style={{ width: `${Math.min(100, (samples.length / TARGET) * 100)}%` }} />
        </div>
        <p className="mt-1 text-xs text-slate-400">{samples.length} / {TARGET} samples</p>
        {done && (
          <button onClick={download} className="mt-4 rounded bg-cyan-600 px-4 py-2 text-sm font-semibold hover:bg-cyan-500">
            Download samples (JSON)
          </button>
        )}
      </div>
    </div>
  )
}
