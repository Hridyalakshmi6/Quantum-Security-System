// A restore only makes sense for a RESTRICT alert whose account is still restricted.
export function canRestore(alert) {
  return alert.level === 'RESTRICT' && alert.userStatus === 'RESTRICTED'
}

// Full class names, so Tailwind can see them.
export const LEVEL_CLASS = {
  WARNING: 'text-yellow-300',
  REAUTHENTICATE: 'text-orange-400',
  RESTRICT: 'text-red-400',
}
