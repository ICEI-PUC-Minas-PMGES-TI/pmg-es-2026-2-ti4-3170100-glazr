import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { beforeEach, expect, it } from 'vitest'

import { server } from '../test/server'
import { App } from './App'

const adminUser = {
  id: '1f5fb5d7-37ba-4e15-9d72-186da2db78d0',
  email: 'admin@glazr.local',
  displayName: 'Administrador do Sistema',
  active: true,
  profiles: ['ADMINISTRADOR'],
  permissions: ['USER_READ', 'USER_CREATE', 'USER_UPDATE', 'USER_STATUS_UPDATE', 'ACCESS_PROFILE_ASSIGN', 'ACCESS_PROFILE_READ'],
}

const mockProfiles = {
  content: [
    { id: '00000000-0000-0000-0000-000000000001', name: 'ADMINISTRADOR', active: true },
    { id: '00000000-0000-0000-0000-000000000002', name: 'VENDEDOR', active: true },
  ],
}

const mockUsers = [
  {
    id: '1f5fb5d7-37ba-4e15-9d72-186da2db78d0',
    email: 'admin@glazr.local',
    displayName: 'Administrador do Sistema',
    active: true,
    accountType: 'EMPLOYEE',
    authenticationMethods: ['PASSWORD'],
    invitationStatus: null,
    invitationExpiresAt: null,
    invitationDeliveryStatus: null,
    accessProfiles: [{ id: '00000000-0000-0000-0000-000000000001', name: 'ADMINISTRADOR' }],
  },
  {
    id: '2f5fb5d7-37ba-4e15-9d72-186da2db78d1',
    email: 'vendedor@glazr.local',
    displayName: 'Vendedor Exemplo',
    active: true,
    accountType: 'EMPLOYEE',
    authenticationMethods: [],
    invitationStatus: 'PENDING',
    invitationExpiresAt: '2026-09-20T12:00:00Z',
    invitationDeliveryStatus: 'SENT',
    accessProfiles: [{ id: '00000000-0000-0000-0000-000000000002', name: 'VENDEDOR' }],
  },
  {
    id: '3f5fb5d7-37ba-4e15-9d72-186da2db78d2',
    email: 'inativo@glazr.local',
    displayName: 'Funcionario Inativo',
    active: false,
    accountType: 'EMPLOYEE',
    authenticationMethods: ['PASSWORD'],
    invitationStatus: null,
    invitationExpiresAt: null,
    invitationDeliveryStatus: null,
    accessProfiles: [{ id: '00000000-0000-0000-0000-000000000002', name: 'VENDEDOR' }],
  },
]

beforeEach(() => {
  window.history.replaceState({}, '', '/')
  server.use(
    http.get('http://localhost/api/v1/auth/me', () => HttpResponse.json(adminUser)),
    http.get('http://localhost/api/v1/auth/csrf', () =>
      HttpResponse.json({ headerName: 'X-XSRF-TOKEN', parameterName: '_csrf', token: 'csrf-test-token' }),
    ),
    http.get('http://localhost/api/v1/users', () => HttpResponse.json({ content: mockUsers })),
    http.get('http://localhost/api/v1/access-profiles', () => HttpResponse.json(mockProfiles)),
  )
})

it('lista funcionários com contadores e permite busca e filtros', async () => {
  window.history.replaceState({}, '', '/admin/users')
  const user = userEvent.setup()
  render(<App />)

  // Verifica carregamento dos itens
  expect(await screen.findByText('Administrador do Sistema')).toBeInTheDocument()
  expect(screen.getByText('Vendedor Exemplo')).toBeInTheDocument()
  expect(screen.getByText('Funcionario Inativo')).toBeInTheDocument()

  // Verifica contadores
  expect(screen.getByText(/Total:/)).toHaveTextContent('Total: 3 (2 ativos, 1 inativos)')

  // Testa busca por nome
  const searchInput = screen.getByPlaceholderText('Buscar por nome ou e-mail...')
  await user.type(searchInput, 'vendedor')
  expect(screen.getByText('Vendedor Exemplo')).toBeInTheDocument()
  expect(screen.queryByText('Administrador do Sistema')).not.toBeInTheDocument()

  // Limpa busca
  await user.clear(searchInput)

  // Testa filtro por status inativo
  const statusSelect = screen.getByLabelText('Filtrar por status')
  await user.selectOptions(statusSelect, 'INACTIVE')
  expect(screen.getByText('Funcionario Inativo')).toBeInTheDocument()
  expect(screen.queryByText('Vendedor Exemplo')).not.toBeInTheDocument()
})

it('consulta o servidor pelo e-mail do 101º funcionário e percorre as páginas', async () => {
  const records = Array.from({ length: 101 }, (_, i) => ({
    ...mockUsers[1], id: String(i), displayName: `Pessoa ${String(i).padStart(3, '0')}`,
    email: `pessoa${i}@glazr.local`,
  }))
  const requests: string[] = []
  server.use(http.get('http://localhost/api/v1/users', ({ request }) => {
    const params = new URL(request.url).searchParams
    const query = params.get('query') ?? ''
    const page = Number(params.get('page') ?? 0)
    const size = Number(params.get('size'))
    requests.push(`${query}/${page}`)
    const matches = records.filter((item) => item.email.includes(query) || item.displayName.includes(query))
    return HttpResponse.json({ content: matches.slice(page * size, (page + 1) * size), totalElements: matches.length })
  }))
  window.history.replaceState({}, '', '/admin/users')
  const user = userEvent.setup()
  render(<App />)
  expect(await screen.findByText('Pessoa 100')).toBeInTheDocument()
  expect(requests).toContain('/1')
  await user.click(screen.getByPlaceholderText('Buscar por nome ou e-mail...'))
  await user.paste('pessoa100@glazr.local')
  await waitFor(() => expect(requests).toContain('pessoa100@glazr.local/0'))
  expect(await screen.findByText('Pessoa 100')).toBeInTheDocument()
  expect(screen.queryByText('Pessoa 099')).not.toBeInTheDocument()
  expect(screen.getByText(/Total:/)).toHaveTextContent('Total: 101 (101 ativos, 0 inativos) · Exibindo 1')
})

it('abre o cadastro pelo painel e envia o convite sem permissão de consultar funcionários', async () => {
  let createdBody: Record<string, unknown> | undefined
  server.use(
    http.get('http://localhost/api/v1/auth/me', () => HttpResponse.json({
      ...adminUser, permissions: ['USER_CREATE', 'ACCESS_PROFILE_ASSIGN', 'ACCESS_PROFILE_READ'],
    })),
    http.post('http://localhost/api/v1/users', async ({ request }) => {
      expect(request.headers.get('X-XSRF-TOKEN')).toBe('csrf-test-token')
      createdBody = (await request.json()) as Record<string, unknown>
      return HttpResponse.json(
        {
          id: '4f5fb5d7-37ba-4e15-9d72-186da2db78d3',
          email: 'novo@glazr.local',
          displayName: 'Novo Funcionario',
          active: true,
          accountType: 'EMPLOYEE',
          authenticationMethods: [],
          invitationStatus: 'PENDING',
          invitationExpiresAt: '2026-09-20T12:00:00Z',
          invitationDeliveryStatus: 'SENT',
          accessProfiles: [{ id: '00000000-0000-0000-0000-000000000002', name: 'VENDEDOR' }],
        },
        { status: 201 },
      )
    }),
  )

  window.history.replaceState({}, '', '/dashboard')
  const user = userEvent.setup()
  render(<App />)

  await user.click(await screen.findByRole('link', { name: /Funcionários/ }))
  expect(window.location.pathname).toBe('/admin/users/new')
  expect(screen.getByRole('link', { name: 'Cancelar' })).toHaveAttribute('href', '/dashboard')
  await user.type(await screen.findByLabelText('Nome completo'), 'Novo Funcionario')
  await user.type(screen.getByLabelText('E-mail corporativo'), 'novo@glazr.local')
  await user.click(screen.getByRole('button', { name: 'Criar e enviar convite' }))

  expect(await screen.findByText(/Convite enviado com sucesso para Novo Funcionario!/)).toBeInTheDocument()
  expect(screen.getByRole('link', { name: 'Voltar ao painel' })).toHaveAttribute('href', '/dashboard')
  expect(createdBody).toEqual({
    displayName: 'Novo Funcionario',
    email: 'novo@glazr.local',
    accessProfileIds: ['00000000-0000-0000-0000-000000000002'],
  })
})

it('mantém a listagem como destino para quem pode consultar funcionários', async () => {
  window.history.replaceState({}, '', '/dashboard')
  const user = userEvent.setup()
  render(<App />)
  await user.click(await screen.findByRole('link', { name: /Funcionários Gerencie/ }))
  expect(await screen.findByText('Vendedor Exemplo')).toBeInTheDocument()
  expect(window.location.pathname).toBe('/admin/users')
})

it('omite o atalho quando faltam permissões para concluir o convite', async () => {
  server.use(http.get('http://localhost/api/v1/auth/me', () => HttpResponse.json({
    ...adminUser, permissions: ['USER_CREATE', 'ACCESS_PROFILE_ASSIGN'],
  })))
  window.history.replaceState({}, '', '/dashboard')
  render(<App />)
  expect(await screen.findByRole('heading', { name: 'Módulos' })).toBeInTheDocument()
  expect(screen.queryByRole('link', { name: /Funcionários/ })).not.toBeInTheDocument()
})

it('oferta cada perfil padrão uma única vez, sem perfis extras', async () => {
  server.use(
    http.get('http://localhost/api/v1/access-profiles', () =>
      HttpResponse.json({
        content: [...mockProfiles.content, { id: '00000000-0000-0000-0000-000000000009', name: 'SMOKE_1a2b', active: true }],
      }),
    ),
  )

  window.history.replaceState({}, '', '/admin/users/new')
  render(<App />)

  expect(await screen.findByRole('checkbox', { name: /Administrador/ })).toBeInTheDocument()
  expect(screen.getAllByRole('checkbox')).toHaveLength(2)
  expect(screen.getAllByRole('heading', { name: 'Vendedor' })).toHaveLength(1)
})

it('edita dados e trata proteção contra desativação do último administrador', async () => {
  server.use(
    http.get('http://localhost/api/v1/users/1f5fb5d7-37ba-4e15-9d72-186da2db78d0', () =>
      HttpResponse.json(mockUsers[0]),
    ),
    http.patch('http://localhost/api/v1/users/1f5fb5d7-37ba-4e15-9d72-186da2db78d0', () =>
      HttpResponse.json(mockUsers[0]),
    ),
    http.patch('http://localhost/api/v1/users/1f5fb5d7-37ba-4e15-9d72-186da2db78d0/status', () =>
      HttpResponse.json(
        {
          status: 409,
          title: 'Conflict',
          detail: 'Não é possível desativar o último administrador ativo',
          code: 'LAST_ACTIVE_ADMINISTRATOR',
          instance: '/api/v1/users/1f5fb5d7-37ba-4e15-9d72-186da2db78d0/status',
          timestamp: '2026-09-14T00:00:00Z',
        },
        { status: 409 },
      ),
    ),
  )

  window.history.replaceState({}, '', '/admin/users/1f5fb5d7-37ba-4e15-9d72-186da2db78d0/edit')
  const user = userEvent.setup()
  render(<App />)

  // Aguarda carregamento
  expect(await screen.findByDisplayValue('Administrador do Sistema')).toBeInTheDocument()

  // Altera status para Inativo
  const statusSelect = screen.getByLabelText('Status do acesso')
  await user.selectOptions(statusSelect, 'false')

  await user.click(screen.getByRole('button', { name: 'Salvar alterações' }))

  expect(
    await screen.findByText('Não é possível inativar ou remover o perfil do último administrador ativo do sistema.'),
  ).toBeInTheDocument()
})

it('agrupa as ações de cada funcionário em um menu', async () => {
  let resendCalled = false
  server.use(
    http.post('http://localhost/api/v1/users/2f5fb5d7-37ba-4e15-9d72-186da2db78d1/invitation/resend', () => {
      resendCalled = true
      return new HttpResponse(null, { status: 204 })
    }),
  )
  window.history.replaceState({}, '', '/admin/users')
  const user = userEvent.setup()
  render(<App />)

  await user.click(await screen.findByRole('button', { name: 'Ações para Administrador do Sistema' }))
  expect(screen.getByRole('menuitem', { name: 'Editar' })).toHaveFocus()
  expect(screen.getByRole('menuitem', { name: 'Inativar' })).toBeInTheDocument()
  expect(screen.queryByRole('menuitem', { name: 'Reenviar convite' })).not.toBeInTheDocument()

  await user.keyboard('{Escape}')
  expect(screen.queryByRole('menu')).not.toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Ações para Administrador do Sistema' })).toHaveFocus()

  await user.click(screen.getByRole('button', { name: 'Ações para Vendedor Exemplo' }))
  expect(screen.getByRole('menuitem', { name: 'Revogar convite' })).toBeInTheDocument()
  await user.click(screen.getByRole('menuitem', { name: 'Reenviar convite' }))

  expect(await screen.findByText('Convite reenviado para vendedor@glazr.local.')).toBeInTheDocument()
  expect(resendCalled).toBe(true)
  expect(screen.queryByRole('menu')).not.toBeInTheDocument()
})

it('abre a edição do funcionário pelo menu de ações', async () => {
  server.use(
    http.get('http://localhost/api/v1/users/3f5fb5d7-37ba-4e15-9d72-186da2db78d2', () => HttpResponse.json(mockUsers[2])),
  )
  window.history.replaceState({}, '', '/admin/users')
  const user = userEvent.setup()
  render(<App />)

  await user.click(await screen.findByRole('button', { name: 'Ações para Funcionario Inativo' }))
  await user.click(screen.getByRole('menuitem', { name: 'Editar' }))

  expect(await screen.findByRole('heading', { name: 'Editar funcionário' })).toBeInTheDocument()
  expect(window.location.pathname).toBe('/admin/users/3f5fb5d7-37ba-4e15-9d72-186da2db78d2/edit')
})

it('trata sessão expirada e retorna à listagem original após novo login', async () => {
  let usersRequests = 0
  server.use(
    http.get('http://localhost/api/v1/users', () => {
      usersRequests += 1
      if (usersRequests === 1) {
        return HttpResponse.json(
          { code: 'AUTHENTICATION_REQUIRED', detail: 'Autenticação necessária' },
          { status: 401 },
        )
      }
      return HttpResponse.json({ content: mockUsers })
    }),
    http.get('http://localhost/api/v1/auth/config', () => HttpResponse.json({ googleEnabled: false })),
    http.post('http://localhost/api/v1/auth/login', () => HttpResponse.json(adminUser)),
  )
  window.history.replaceState({}, '', '/admin/users?status=ACTIVE')
  const user = userEvent.setup()
  render(<App />)

  expect(await screen.findByRole('heading', { name: 'Acesse sua conta' })).toBeInTheDocument()
  expect(screen.getByRole('alert')).toHaveTextContent('Sua sessão expirou. Entre novamente.')
  expect(window.location.pathname).toBe('/login')

  await user.type(screen.getByLabelText('E-mail'), 'admin@glazr.local')
  await user.type(screen.getByLabelText('Senha'), 'senha-local-segura')
  await user.click(screen.getByRole('button', { name: 'Entrar' }))

  expect(await screen.findByText('Administrador do Sistema')).toBeInTheDocument()
  await waitFor(() => {
    expect(window.location.pathname).toBe('/admin/users')
    expect(window.location.search).toBe('?status=ACTIVE')
    expect(usersRequests).toBe(2)
  })
})
