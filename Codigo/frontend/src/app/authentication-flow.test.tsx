import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { beforeEach, expect, it } from 'vitest'

import { server } from '../test/server'
import { App } from './App'

const authenticatedUser = {
  id: '1f5fb5d7-37ba-4e15-9d72-186da2db78d0',
  email: 'gestor@example.invalid',
  displayName: 'Gestor da Vidraçaria',
  active: true,
  profiles: ['ADMINISTRADOR'],
  permissions: ['USER_READ'],
}

const authenticationRequired = {
  status: 401,
  title: 'Unauthorized',
  detail: 'Autenticação necessária',
  code: 'AUTHENTICATION_REQUIRED',
  instance: '/api/v1/auth/me',
  timestamp: '2026-08-31T00:00:00Z',
}

beforeEach(() => {
  window.history.replaceState({}, '', '/')
  server.use(http.get('http://localhost/api/v1/auth/config', () =>
    HttpResponse.json({ googleEnabled: false }),
  ))
})

it('entra com sessão e CSRF válidos', async () => {
  window.history.replaceState({}, '', '/login')
  server.use(
    http.get('http://localhost/api/v1/auth/me', () =>
      HttpResponse.json(authenticationRequired, { status: 401 }),
    ),
    http.get('http://localhost/api/v1/auth/csrf', () =>
      HttpResponse.json({
        headerName: 'X-XSRF-TOKEN',
        parameterName: '_csrf',
        token: 'csrf-test-token',
      }),
    ),
    http.post('http://localhost/api/v1/auth/login', async ({ request }) => {
      const credentials = (await request.json()) as Record<string, string>
      const validRequest =
        request.headers.get('X-XSRF-TOKEN') === 'csrf-test-token' &&
        credentials.email === 'gestor@example.invalid' &&
        credentials.password === 'senha-local-segura'
      return validRequest
        ? HttpResponse.json(authenticatedUser)
        : HttpResponse.json({ code: 'INVALID_CSRF_TOKEN', detail: 'Acesso negado' }, { status: 403 })
    }),
  )

  const user = userEvent.setup()
  render(<App />)

  await user.type(await screen.findByLabelText('E-mail'), 'gestor@example.invalid')
  await user.type(screen.getByLabelText('Senha'), 'senha-local-segura')
  await user.click(screen.getByRole('button', { name: 'Entrar' }))

  expect(await screen.findByText('Olá, Gestor da Vidraçaria')).toBeInTheDocument()
  expect(screen.getByRole('link', { name: 'Página Inicial' })).toHaveAttribute('href', '/')
  expect(screen.getByRole('link', { name: 'Painel' })).toHaveAttribute('href', '/dashboard')
  expect(window.location.pathname).toBe('/dashboard')
})

it('retorna à rota protegida original com query string após o login', async () => {
  window.history.replaceState({}, '', '/dashboard?tab=resumo')
  server.use(
    http.get('http://localhost/api/v1/auth/me', () =>
      HttpResponse.json(authenticationRequired, { status: 401 }),
    ),
    http.get('http://localhost/api/v1/auth/csrf', () =>
      HttpResponse.json({ headerName: 'X-XSRF-TOKEN', parameterName: '_csrf', token: 'csrf-token' }),
    ),
    http.post('http://localhost/api/v1/auth/login', () => HttpResponse.json(authenticatedUser)),
  )

  const user = userEvent.setup()
  render(<App />)
  await user.type(await screen.findByLabelText('E-mail'), 'gestor@example.invalid')
  await user.type(screen.getByLabelText('Senha'), 'senha-local-segura')
  await user.click(screen.getByRole('button', { name: 'Entrar' }))

  expect(await screen.findByText('Olá, Gestor da Vidraçaria')).toBeInTheDocument()
  await waitFor(() => {
    expect(window.location.pathname).toBe('/dashboard')
    expect(window.location.search).toBe('?tab=resumo')
  })
})

it('mostra CTA pública na landing para visitante', async () => {
  server.use(http.get('http://localhost/api/v1/auth/me', () => HttpResponse.json(authenticationRequired, { status: 401 })))

  render(<App />)

  const callToActions = await screen.findAllByRole('link', { name: 'Entrar no sistema' })
  expect(callToActions).toHaveLength(2)
  callToActions.forEach((link) => expect(link).toHaveAttribute('href', '/login'))
  expect(screen.getByText('Glazr')).toBeInTheDocument()
})

it('troca a landing para painel quando autenticado', async () => {
  server.use(http.get('http://localhost/api/v1/auth/me', () => HttpResponse.json(authenticatedUser)))

  render(<App />)

  const callToActions = await screen.findAllByRole('link', { name: 'Ir para o Painel' })
  expect(callToActions).toHaveLength(2)
  callToActions.forEach((link) => expect(link).toHaveAttribute('href', '/dashboard'))
  expect(screen.getByRole('link', { name: 'Glazr — página inicial' })).toBeInTheDocument()
})

it('mostra erro genérico e limpa a senha quando as credenciais são inválidas', async () => {
  window.history.replaceState({}, '', '/login')
  server.use(
    http.get('http://localhost/api/v1/auth/me', () =>
      HttpResponse.json(authenticationRequired, { status: 401 }),
    ),
    http.get('http://localhost/api/v1/auth/csrf', () =>
      HttpResponse.json({ headerName: 'X-XSRF-TOKEN', parameterName: '_csrf', token: 'csrf-token' }),
    ),
    http.post('http://localhost/api/v1/auth/login', () =>
      HttpResponse.json(
        {
          status: 401,
          title: 'Unauthorized',
          detail: 'Credenciais inválidas',
          code: 'AUTHENTICATION_FAILED',
          instance: '/api/v1/auth/login',
          timestamp: '2026-08-31T00:00:00Z',
        },
        { status: 401 },
      ),
    ),
  )

  const user = userEvent.setup()
  render(<App />)

  await user.type(await screen.findByLabelText('E-mail'), 'desconhecido@example.invalid')
  const password = screen.getByLabelText('Senha')
  await user.type(password, 'senha-incorreta')
  await user.click(screen.getByRole('button', { name: 'Entrar' }))

  expect(await screen.findByRole('alert')).toHaveTextContent('E-mail ou senha inválidos.')
  expect(password).toHaveValue('')
})

it('explica o limite de tentativas e permite entrar após a liberação', async () => {
  window.history.replaceState({}, '', '/login')
  let rateLimited = true
  server.use(
    http.get('http://localhost/api/v1/auth/me', () =>
      HttpResponse.json(authenticationRequired, { status: 401 }),
    ),
    http.get('http://localhost/api/v1/auth/csrf', () =>
      HttpResponse.json({ headerName: 'X-XSRF-TOKEN', parameterName: '_csrf', token: 'csrf-token' }),
    ),
    http.post('http://localhost/api/v1/auth/login', () =>
      rateLimited
        ? HttpResponse.json(
            { status: 429, code: 'LOGIN_RATE_LIMITED' },
            { status: 429, headers: { 'Retry-After': '12' } },
          )
        : HttpResponse.json(authenticatedUser),
    ),
  )

  const user = userEvent.setup()
  render(<App />)
  await user.type(await screen.findByLabelText('E-mail'), 'gestor@example.invalid')
  const password = screen.getByLabelText('Senha')
  await user.type(password, 'senha-local-segura')
  await user.click(screen.getByRole('button', { name: 'Entrar' }))

  expect(await screen.findByRole('alert')).toHaveTextContent(
    'Muitas tentativas de acesso. Aguarde 12 segundos e tente novamente.',
  )
  expect(password).toHaveValue('')
  expect(window.location.pathname).toBe('/login')
  rateLimited = false
  await user.type(password, 'senha-local-segura')
  await user.click(screen.getByRole('button', { name: 'Entrar' }))
  expect(await screen.findByText('Olá, Gestor da Vidraçaria')).toBeInTheDocument()
})

it('redireciona visitante sem sessão para o login ao acessar rota protegida', async () => {
  window.history.replaceState({}, '', '/dashboard')
  server.use(
    http.get('http://localhost/api/v1/auth/me', () =>
      HttpResponse.json(authenticationRequired, { status: 401 }),
    ),
  )

  render(<App />)

  expect(await screen.findByRole('heading', { name: 'Acesse sua conta' })).toBeInTheDocument()
  await waitFor(() => expect(window.location.pathname).toBe('/login'))
})

it('restaura a sessão e encerra o acesso usando CSRF', async () => {
  window.history.replaceState({}, '', '/dashboard')
  server.use(
    http.get('http://localhost/api/v1/auth/me', () => HttpResponse.json(authenticatedUser)),
    http.get('http://localhost/api/v1/auth/csrf', () =>
      HttpResponse.json({
        headerName: 'X-XSRF-TOKEN',
        parameterName: '_csrf',
        token: 'logout-csrf-token',
      }),
    ),
    http.post('http://localhost/api/v1/auth/logout', ({ request }) =>
      request.headers.get('X-XSRF-TOKEN') === 'logout-csrf-token'
        ? new HttpResponse(null, { status: 204 })
        : HttpResponse.json({ code: 'INVALID_CSRF_TOKEN' }, { status: 403 }),
    ),
  )

  const user = userEvent.setup()
  render(<App />)

  expect(await screen.findByText('Olá, Gestor da Vidraçaria')).toBeInTheDocument()
  await user.click(screen.getByRole('button', { name: 'Sair' }))

  expect(await screen.findByRole('heading', { name: 'Acesse sua conta' })).toBeInTheDocument()
  expect(window.location.pathname).toBe('/login')
})
