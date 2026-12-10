import { describe, it, expect } from 'vitest'
import { MIN_IMPOSTOR_USERS, TARGET_SAMPLES, gateHint, progressPercent, statusLabel } from './enrolment'

describe('progressPercent', () => {
  it('is clamped between 0 and 100', () => {
    expect(progressPercent(0)).toBe(0)
    expect(progressPercent(TARGET_SAMPLES / 2)).toBe(50)
    expect(progressPercent(TARGET_SAMPLES * 3)).toBe(100)
    expect(progressPercent(undefined)).toBe(0)
  })
})

describe('gateHint', () => {
  it('asks for more samples first', () => {
    expect(gateHint({ sampleCount: TARGET_SAMPLES - 4 })).toBe(
      `Type 4 more samples to reach ${TARGET_SAMPLES}.`)
  })

  it('then asks for other enrolled users', () => {
    expect(gateHint({ sampleCount: TARGET_SAMPLES, otherEnrolledUsers: 1 })).toContain(
      `2 more enrolled users`)
    expect(gateHint({ sampleCount: TARGET_SAMPLES, otherEnrolledUsers: MIN_IMPOSTOR_USERS - 1 }))
      .toContain('1 more enrolled user ')
  })

  it('is ready when both gates are met', () => {
    expect(gateHint({ sampleCount: TARGET_SAMPLES, otherEnrolledUsers: MIN_IMPOSTOR_USERS }))
      .toBe('Ready to train.')
  })

  it('prefers the server reason when present', () => {
    expect(gateHint({ blockedReason: 'server says no' })).toBe('server says no')
  })
})

describe('statusLabel', () => {
  it('maps known and unknown statuses', () => {
    expect(statusLabel('ACTIVE')).toBe('Active')
    expect(statusLabel('PENDING')).toBe('Not trained')
    expect(statusLabel('WHAT')).toBe('Not trained')
  })
})
