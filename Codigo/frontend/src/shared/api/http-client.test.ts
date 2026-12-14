import { afterEach, describe, expect, it, vi } from 'vitest'

import { currentAuthEpoch, subscribeToAuthFailure } from './auth-failure-events'
import { requestJson } from './http-client'

describe('requestJson', () => {
  afterEach(() => vi.unstubAllGlobals())

  it('converte uma falha de rede em ApiError e preserva a sessão', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('Failed to fetch')))
    const listener = vi.fn()
    const unsubscribe = subscribeToAuthFailure(listener)
    try {
      await expect(requestJson('/api/v1/users')).rejects.toMatchObject({
        name: 'ApiError',
        status: 0,
      })
      expect(listener).not.toHaveBeenCalled()
    } finally {
      unsubscribe()
    }
  })

  it('transforma Problem Details em um erro de API seguro', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue(
        new Response(
          JSON.stringify({
            status: 401,
            title: 'Unauthorized',
            detail: 'Credenciais inválidas',
            code: 'AUTHENTICATION_FAILED',
            instance: '/api/v1/auth/login',
            timestamp: '2026-08-31T00:00:00Z',
          }),
          {
            status: 401,
            headers: { 'Content-Type': 'application/problem+json' },
          },
        ),
      ),
    )

    await expect(requestJson('/api/v1/auth/login', {}, { suppressAuthFailure: true })).rejects.toMatchObject({
      name: 'ApiError',
      status: 401,
      code: 'AUTHENTICATION_FAILED',
      message: 'Credenciais inválidas',
    })
  })

  it('publica uma falha de autenticação com a época da requisição', async () => {
    const listener = vi.fn()
    const unsubscribe = subscribeToAuthFailure(listener)
    const epoch = currentAuthEpoch()
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(
      JSON.stringify({ code: 'AUTHENTICATION_REQUIRED', detail: 'Autenticação necessária' }),
      { status: 401, headers: { 'Content-Type': 'application/problem+json' } },
    )))

    try {
      await expect(requestJson('/api/v1/users')).rejects.toMatchObject({ status: 401 })
      expect(listener).toHaveBeenCalledExactlyOnceWith({ epoch })
    } finally {
      unsubscribe()
    }
  })

  it('não publica falha quando o fluxo suprime o tratamento global', async () => {
    const listener = vi.fn()
    const unsubscribe = subscribeToAuthFailure(listener)
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(
      JSON.stringify({ code: 'AUTHENTICATION_FAILED', detail: 'Credenciais inválidas' }),
      { status: 401, headers: { 'Content-Type': 'application/problem+json' } },
    )))

    try {
      await expect(requestJson('/api/v1/auth/login', {}, { suppressAuthFailure: true }))
        .rejects.toMatchObject({ status: 401 })
      expect(listener).not.toHaveBeenCalled()
    } finally {
      unsubscribe()
    }
  })
})
