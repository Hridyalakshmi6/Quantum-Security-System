// Stat cards and chart rows for the overview page. Keys match GET /api/admin/dashboard.
export const CARDS = [
  { key: 'totalUsers', label: 'Registered users' },
  { key: 'activeSessions', label: 'Active sessions' },
  { key: 'restrictedUsers', label: 'Restricted accounts' },
  { key: 'restrictedSessions', label: 'Restricted sessions' },
  { key: 'openAlerts', label: 'Open alerts' },
  { key: 'securityEvents24h', label: 'Security events (24h)' },
]

export const ACTIVITY = [
  { key: 'successfulLogins24h', label: 'Logins' },
  { key: 'failedLogins24h', label: 'Failed logins' },
  { key: 'unauthorizedAttempts24h', label: 'Unauthorized' },
  { key: 'impostorDetections24h', label: 'Impostor' },
  { key: 'hostAlerts24h', label: 'Host IDS' },
  { key: 'networkAlerts24h', label: 'Network IDS' },
]

export function toChartData(stats) {
  return ACTIVITY.map((a) => ({ name: a.label, count: Number(stats?.[a.key] ?? 0) }))
}
