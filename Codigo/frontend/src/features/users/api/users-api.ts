import { csrfRequest } from '../../../shared/api/csrf-client'
import { requestJson } from '../../../shared/api/http-client'
import type { Page } from '../../../shared/api/page'

export interface UserSummary {
  id: string
  email: string
  displayName: string
  active: boolean
  accountType: string
  authenticationMethods: string[]
  invitationStatus: string | null
  invitationExpiresAt: string | null
  invitationDeliveryStatus: string | null
  accessProfiles: Array<{ id: string; name: string }>
}

export interface AccessProfile {
  id: string
  name: string
  active: boolean
}

export const listUsers = (params: { query?: string; active?: boolean; page?: number; size?: number } = {}, signal?: AbortSignal) => {
  const queryParams = new URLSearchParams({ size: String(params.size ?? 100), sort: 'displayName,asc' })
  queryParams.append('sort', 'id,asc')
  if (params.page) queryParams.set('page', String(params.page))
  if (params.query) queryParams.set('query', params.query)
  if (params?.active !== undefined) queryParams.set('active', String(params.active))
  return requestJson<Page<UserSummary>>(`/api/v1/users?${queryParams.toString()}`, { signal })
}

export async function listMatchingUsers(query: string, signal: AbortSignal) {
  const first = await listUsers({ query }, signal)
  const users = [...first.content]
  for (let page = 1; users.length < (first.totalElements ?? users.length); page++) {
    const next = await listUsers({ query, page }, signal)
    if (!next.content.length) break
    users.push(...next.content)
  }
  return users
}

export const getUser = (id: string) => requestJson<UserSummary>(`/api/v1/users/${id}`)

export const listProfiles = () => requestJson<Page<AccessProfile>>('/api/v1/access-profiles?size=100&sort=name,asc')

export const createUser = (body: { email: string; displayName: string; accessProfileIds: string[] }) =>
  csrfRequest<UserSummary>('/api/v1/users', { method: 'POST', body: JSON.stringify(body) })

export const updateUser = (id: string, body: { email: string; displayName: string; accessProfileIds: string[] }) =>
  csrfRequest<UserSummary>(`/api/v1/users/${id}`, { method: 'PATCH', body: JSON.stringify(body) })

export const resendInvitation = (id: string) => csrfRequest(`/api/v1/users/${id}/invitation/resend`, { method: 'POST' })

export const revokeInvitation = (id: string) => csrfRequest(`/api/v1/users/${id}/invitation/revoke`, { method: 'POST' })

export const updateUserStatus = (id: string, active: boolean) =>
  csrfRequest<UserSummary>(`/api/v1/users/${id}/status`, {
    method: 'PATCH',
    body: JSON.stringify({ active }),
  })

