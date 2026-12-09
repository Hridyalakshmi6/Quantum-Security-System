import { describe, it, expect } from 'vitest'
import { visibleNav, NAV } from './nav'

describe('visibleNav', () => {
  it('shows every admin page to a user holding all the permissions', () => {
    const all = NAV.map((n) => n.permission)
    expect(visibleNav(all).map((n) => n.label)).toEqual(['Overview', 'Alerts', 'Users', 'Audit log'])
  })

  it('shows nothing to an employee', () => {
    expect(visibleNav(['RESOURCE_READ', 'RESOURCE_WRITE'])).toEqual([])
  })

  it('shows only the pages that match the permissions held', () => {
    expect(visibleNav(['USER_READ']).map((n) => n.label)).toEqual(['Users'])
  })

  it('treats missing permissions as none', () => {
    expect(visibleNav(undefined)).toEqual([])
    expect(visibleNav([])).toEqual([])
  })
})
