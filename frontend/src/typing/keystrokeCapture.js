// Turns raw keydown/keyup events into the 21 model features (seconds).
// Events: { type: 'down'|'up', key, code, t (ms), repeat?, shift? }

export const PASSPHRASE = '.tie5Roanl'

// Must match feature_columns() in ml-service/authentication/preprocessing.py
export const FEATURE_NAMES = [
  'H.period', 'UD.period.t', 'H.t', 'UD.t.i', 'H.i', 'UD.i.e', 'H.e',
  'UD.e.five', 'H.five', 'UD.five.Shift.r', 'H.Shift.r', 'UD.Shift.r.o',
  'H.o', 'UD.o.a', 'H.a', 'UD.a.n', 'H.n', 'UD.n.l', 'H.l',
  'UD.l.Return', 'H.Return',
]

// Expected event.key of each keydown, in order (capital R needs Shift).
const EXPECTED = ['.', 't', 'i', 'e', '5', 'R', 'o', 'a', 'n', 'l', 'Enter']
const R_INDEX = 5
const SHIFT_CODES = new Set(['ShiftLeft', 'ShiftRight'])

export function extractFeatures(events) {
  const downs = []
  const open = new Map() // physical key code -> index in downs

  for (const e of events) {
    if (SHIFT_CODES.has(e.code)) continue // Shift is validated via R's shift flag
    if (e.type === 'down') {
      if (e.repeat) continue // ignore auto-repeat
      open.set(e.code, downs.length)
      downs.push({ key: e.key, down: e.t, up: null, shift: !!e.shift })
    } else if (e.type === 'up') {
      const i = open.get(e.code) // keyup pairs by code: Shift may release first
      if (i === undefined) continue
      downs[i].up = e.t
      open.delete(e.code)
    }
  }

  if (downs.length !== EXPECTED.length) {
    return { ok: false, reason: `expected ${EXPECTED.length} keys, got ${downs.length}` }
  }
  for (let k = 0; k < EXPECTED.length; k++) {
    if (downs[k].key !== EXPECTED[k]) {
      return { ok: false, reason: `character ${k + 1} does not match the phrase` }
    }
  }
  if (!downs[R_INDEX].shift) return { ok: false, reason: 'hold Shift for the capital R' }
  if (downs.some((d) => d.up === null)) return { ok: false, reason: 'a key was not released' }
  if (downs.some((d) => d.up < d.down)) return { ok: false, reason: 'timing went backwards' }

  const sec = (a, b) => (b - a) / 1000
  const features = []
  for (let k = 0; k < downs.length; k++) {
    features.push(sec(downs[k].down, downs[k].up)) // H (hold)
    if (k < downs.length - 1) features.push(sec(downs[k].up, downs[k + 1].down)) // UD (flight)
  }
  if (!features.every(Number.isFinite)) return { ok: false, reason: 'invalid timing' }
  return { ok: true, features }
}