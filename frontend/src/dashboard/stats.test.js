import { describe, it, expect } from 'vitest'
import { toChartData, ACTIVITY } from './stats'

describe('toChartData', () => {
  it('maps every activity key to a labelled row', () => {
    const rows = toChartData({
      successfulLogins24h: 5, failedLogins24h: 2, unauthorizedAttempts24h: 1,
      impostorDetections24h: 0, hostAlerts24h: 3, networkAlerts24h: 4,
    })
    expect(rows).toHaveLength(ACTIVITY.length)
    expect(rows[0]).toEqual({ name: 'Logins', count: 5 })
    expect(rows[4]).toEqual({ name: 'Host IDS', count: 3 })
  })

  it('treats missing values as zero', () => {
    expect(toChartData({}).every((r) => r.count === 0)).toBe(true)
    expect(toChartData(undefined)).toHaveLength(ACTIVITY.length)
  })
})
