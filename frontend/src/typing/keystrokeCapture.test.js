import { describe, it, expect } from 'vitest'
import { extractFeatures, FEATURE_NAMES } from './keystrokeCapture'

const KEYS = [
  ['.', 'Period'], ['t', 'KeyT'], ['i', 'KeyI'], ['e', 'KeyE'], ['5', 'Digit5'],
  ['R', 'KeyR'], ['o', 'KeyO'], ['a', 'KeyA'], ['n', 'KeyN'], ['l', 'KeyL'],
  ['Enter', 'Enter'],
]

// Simulated typing (ms): each key held `hold`, next key pressed `gap` after release.
function typed({ hold = 100, gap = 50 } = {}) {
  const ev = []
  let t = 1000
  for (const [key, code] of KEYS) {
    const isR = key === 'R'
    if (isR) ev.push({ type: 'down', key: 'Shift', code: 'ShiftLeft', t: t - 20, shift: true })
    ev.push({ type: 'down', key, code, t, shift: isR })
    ev.push({ type: 'up', key, code, t: t + hold, shift: isR })
    if (isR) ev.push({ type: 'up', key: 'Shift', code: 'ShiftLeft', t: t + hold + 10 })
    t += hold + gap
  }
  return ev.sort((a, b) => a.t - b.t)
}

describe('extractFeatures', () => {
  it('uses the model feature order (21 names)', () => {
    expect(FEATURE_NAMES).toHaveLength(21)
    expect(FEATURE_NAMES[0]).toBe('H.period')
    expect(FEATURE_NAMES[9]).toBe('UD.five.Shift.r')
    expect(FEATURE_NAMES[20]).toBe('H.Return')
  })

  it('computes hold and flight times in seconds, interleaved', () => {
    const r = extractFeatures(typed())
    expect(r.ok).toBe(true)
    expect(r.features).toHaveLength(21)
    r.features.forEach((v, i) => expect(v).toBeCloseTo(i % 2 === 0 ? 0.1 : 0.05, 6))
  })

  it('gives negative flight time when keys overlap', () => {
    const r = extractFeatures(typed({ gap: -30 }))
    expect(r.ok).toBe(true)
    expect(r.features[1]).toBeCloseTo(-0.03, 6)
  })

  it('rejects a wrong character', () => {
    const ev = typed().map((e) => (e.code === 'KeyO' ? { ...e, key: 'O' } : e))
    expect(extractFeatures(ev).ok).toBe(false)
  })

  it('rejects R typed without Shift', () => {
    const ev = typed().map((e) => (e.code === 'KeyR' ? { ...e, shift: false } : e))
    expect(extractFeatures(ev).ok).toBe(false)
  })

  it('rejects an attempt containing Backspace', () => {
    const ev = [...typed(),
      { type: 'down', key: 'Backspace', code: 'Backspace', t: 1500 },
      { type: 'up', key: 'Backspace', code: 'Backspace', t: 1510 }].sort((a, b) => a.t - b.t)
    expect(extractFeatures(ev).ok).toBe(false)
  })

  it('ignores auto-repeat keydowns', () => {
    const ev = [...typed(), { type: 'down', key: 't', code: 'KeyT', t: 1200, repeat: true }]
      .sort((a, b) => a.t - b.t)
    expect(extractFeatures(ev).ok).toBe(true)
  })

  it('rejects when a key is never released', () => {
    const ev = typed().filter((e) => !(e.type === 'up' && e.code === 'KeyL'))
    expect(extractFeatures(ev).ok).toBe(false)
  })
})
