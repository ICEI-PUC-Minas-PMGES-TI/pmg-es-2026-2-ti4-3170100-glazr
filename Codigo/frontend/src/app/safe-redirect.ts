const DEFAULT_AUTHENTICATED_ROUTE = '/dashboard'
const LOCAL_ORIGIN = 'http://glazr.local'
const PUBLIC_PATHS = new Set(['/', '/login', '/activate', '/forgot-password', '/reset-password'])

export function safeRedirectFromState(state: unknown): string {
  if (typeof state !== 'object' || state === null || !('from' in state)) {
    return DEFAULT_AUTHENTICATED_ROUTE
  }
  return safeRedirectTarget(state.from)
}

export function safeRedirectTarget(value: unknown): string {
  if (typeof value !== 'string' || !value.startsWith('/') || value.startsWith('//')) {
    return DEFAULT_AUTHENTICATED_ROUTE
  }

  try {
    const target = new URL(value, LOCAL_ORIGIN)
    const normalizedPath = target.pathname.length > 1
      ? target.pathname.replace(/\/+$/, '')
      : target.pathname
    if (target.origin !== LOCAL_ORIGIN || target.pathname.startsWith('//')
      || PUBLIC_PATHS.has(normalizedPath)) {
      return DEFAULT_AUTHENTICATED_ROUTE
    }
    return target.pathname + target.search
  } catch {
    return DEFAULT_AUTHENTICATED_ROUTE
  }
}
