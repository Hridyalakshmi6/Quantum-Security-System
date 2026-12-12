import { describe, it, expect } from 'vitest'
import {
  MIN_IMPOSTOR_USERS,
  PRACTICE_ATTEMPTS,
  TARGET_SAMPLES,
  classifyAttempt,
  gateHint,
  progressPercent,
  statusLabel,
} from './enrolment'

describe('classifyAttempt', () => {
  it('treats the first accepted attempt as practice 1 of 10', () => {
    expect(classifyAttempt(0)).toEqual({
      practice: true, attempt: 1, target: PRACTICE_ATTEMPTS, label: 'practice 1/10',
    })
  })

  it('keeps the tenth accepted attempt in the practice phase', () => {
    expect(classifyAttempt(9)).toEqual({
      practice: true, attempt: 10, target: PRACTICE_ATTEMPTS, label: 'practice 10/10',
    })
  })

  it('sends attempts after the practice phase to the server', () => {
    expect(classifyAttempt(PRACTICE_ATTEMPTS)).toEqual({
      practice: false, attempt: 11, target: PRACTICE_ATTEMPTS, label: null,
    })
    expect(classifyAttempt(PRACTICE_ATTEMPTS + 5).practice).toBe(false)
  })

  it('normalises missing or nonsense counts to zero', () => {
    expect(classifyAttempt(undefined).label).toBe('practice 1/10')
    expect(classifyAttempt(-3).label).toBe('practice 1/10')
    expect(classifyAttempt(Number.NaN).label).toBe('practice 1/10')
  })

  it('honours a custom practice target', () => {
    expect(classifyAttempt(2, 3)).toEqual({
      practice: true, attempt: 3, target: 3, label: 'practice 3/3',
    })
    expect(classifyAttempt(3, 3).practice).toBe(false)
  })
})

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
