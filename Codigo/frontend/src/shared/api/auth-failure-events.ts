export interface AuthFailureEvent {
  epoch: number
}

type AuthFailureListener = (event: AuthFailureEvent) => void

const listeners = new Set<AuthFailureListener>()
let authEpoch = 0

export function currentAuthEpoch(): number {
  return authEpoch
}

export function advanceAuthEpoch(): number {
  authEpoch += 1
  return authEpoch
}

export function publishAuthFailure(event: AuthFailureEvent): void {
  listeners.forEach((listener) => listener(event))
}

export function subscribeToAuthFailure(listener: AuthFailureListener): () => void {
  listeners.add(listener)
  return () => listeners.delete(listener)
}
