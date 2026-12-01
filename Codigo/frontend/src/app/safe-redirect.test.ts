import { describe, expect, it } from 'vitest'

import { safeRedirectFromState, safeRedirectTarget } from './safe-redirect'

describe('safeRedirectTarget', () => {
  it('preserva uma rota interna e sua query string', () => {
    expect(safeRedirectTarget('/admin/users?status=ACTIVE')).toBe('/admin/users?status=ACTIVE')
  })

  it('remove fragmentos da URL', () => {
    expect(safeRedirectTarget('/inventory?status=LOW#token=secreto')).toBe('/inventory?status=LOW')
  })

  it.each([
    'https://evil.example/dashboard',
    '//evil.example/dashboard',
    '/a/..//evil.com',
    '/a/..//login',
    'javascript:alert(1)',
    '/login',
    '/login/',
    '/activate',
    '/forgot-password',
    '/reset-password',
    '/',
  ])('usa o dashboard para destino inseguro ou público: %s', (target) => {
    expect(safeRedirectTarget(target)).toBe('/dashboard')
  })

  it('lê somente a propriedade from de um estado válido', () => {
    expect(safeRedirectFromState({ from: '/glasses?active=true' })).toBe('/glasses?active=true')
    expect(safeRedirectFromState(null)).toBe('/dashboard')
    expect(safeRedirectFromState({ from: 'https://evil.example' })).toBe('/dashboard')
  })
})
