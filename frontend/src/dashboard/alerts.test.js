import { describe, it, expect } from 'vitest'
import { canRestore } from './alerts'

describe('canRestore', () => {
  it('is true for a RESTRICT alert on a restricted account', () => {
    expect(canRestore({ level: 'RESTRICT', userStatus: 'RESTRICTED' })).toBe(true)
  })
  it('is false once the account is active again', () => {
    expect(canRestore({ level: 'RESTRICT', userStatus: 'ACTIVE' })).toBe(false)
  })
  it('is false for lower alert levels', () => {
    expect(canRestore({ level: 'WARNING', userStatus: 'RESTRICTED' })).toBe(false)
    expect(canRestore({ level: 'REAUTHENTICATE', userStatus: 'RESTRICTED' })).toBe(false)
  })
})
