// Pure helpers for the enrolment page. The backend is still the authority: these only
// describe progress and what to tell the user.
export const TARGET_SAMPLES = 40
export const MIN_IMPOSTOR_USERS = 3

export const STATUS_LABEL = {
  PENDING: 'Not trained',
  INSUFFICIENT_IMPOSTORS: 'Waiting for other users',
  ACTIVE: 'Active',
}

export function statusLabel(status) {
  return STATUS_LABEL[status] ?? STATUS_LABEL.PENDING
}

export function progressPercent(sampleCount, target = TARGET_SAMPLES) {
  if (!Number.isFinite(sampleCount) || sampleCount <= 0) return 0
  return Math.min(100, Math.round((sampleCount / target) * 100))
}

export function gateHint({ sampleCount = 0, otherEnrolledUsers = 0, blockedReason } = {}) {
  if (blockedReason) return blockedReason
  if (sampleCount < TARGET_SAMPLES) {
    const left = TARGET_SAMPLES - sampleCount
    return `Type ${left} more sample${left === 1 ? '' : 's'} to reach ${TARGET_SAMPLES}.`
  }
  if (otherEnrolledUsers < MIN_IMPOSTOR_USERS) {
    const need = MIN_IMPOSTOR_USERS - otherEnrolledUsers
    return `Needs ${need} more enrolled user${need === 1 ? '' : 's'} (minimum ${MIN_IMPOSTOR_USERS}) to supply impostor samples.`
  }
  return 'Ready to train.'
}
