// Which dashboard links a user sees. The server enforces access regardless of this list.
export const NAV = [
  { to: '/', label: 'Overview', permission: 'DASHBOARD_VIEW' },
  { to: '/alerts', label: 'Alerts', permission: 'ALERT_MANAGE' },
  { to: '/users', label: 'Users', permission: 'USER_READ' },
  { to: '/audit', label: 'Audit log', permission: 'AUDIT_READ' },
]

export function visibleNav(permissions) {
  const have = new Set(permissions ?? [])
  return NAV.filter((n) => have.has(n.permission))
}
