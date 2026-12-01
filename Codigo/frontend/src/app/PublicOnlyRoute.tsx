import { Navigate, Outlet, useLocation } from 'react-router-dom'

import { useAuth } from '../features/auth/hooks/use-auth'
import { safeRedirectFromState } from './safe-redirect'
import { AppLoading } from '../shared/components/AppLoading'

export function PublicOnlyRoute() {
  const { status } = useAuth()
  const location = useLocation()

  if (status === 'loading') return <AppLoading />
  if (status === 'authenticated') {
    return <Navigate to={safeRedirectFromState(location.state)} replace />
  }
  return <Outlet />
}
