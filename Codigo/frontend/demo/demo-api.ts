/**
 * API falsa para rodar as telas sem backend e sem login: `npm run dev:demo`.
 * Só existe no servidor de desenvolvimento do Vite; não entra no build.
 */
import type { Plugin } from 'vite'

const now = '2026-12-01T12:00:00Z'
const permissions = ['USER_READ', 'USER_CREATE', 'USER_UPDATE', 'USER_STATUS_UPDATE', 'ACCESS_PROFILE_ASSIGN', 'ACCESS_PROFILE_READ',
  'GLASS_READ', 'GLASS_CREATE', 'GLASS_UPDATE', 'GLASS_DELETE', 'KIT_READ', 'KIT_CREATE', 'KIT_UPDATE', 'KIT_DELETE']

const me = { id: 'u1', email: 'demo@glazr.example', displayName: 'Ana Souza', active: true,
  profiles: ['ADMINISTRADOR'], permissions, authenticationMethods: ['PASSWORD'] }

const profiles = [
  { id: 'p1', name: 'ADMINISTRADOR', active: true },
  { id: 'p2', name: 'VENDEDOR', active: true },
]

const employee = (id: string, displayName: string, profile: number, active = true) => ({
  id, displayName, active, email: `${displayName.split(' ')[0].toLowerCase()}@glazr.example`,
  accountType: 'EMPLOYEE', authenticationMethods: ['PASSWORD'], invitationStatus: null,
  invitationExpiresAt: null, invitationDeliveryStatus: null, accessProfiles: [profiles[profile]],
})
const users = [employee('u1', 'Ana Souza', 0), employee('u2', 'Bruno Lima', 1),
  employee('u3', 'Carla Nunes', 1), employee('u4', 'Diego Alves', 1, false)]

const rows = [
  ['Temperado', 8, 'Lapidado', 'Incolor', 180, 48.6, 20],
  ['Temperado', 10, 'Lapidado', 'Incolor', 240, 33.2, 18],
  ['Laminado', 8, 'Lapidado', 'Verde', 320, 9.4, 15],
  ['Espelho', 4, 'Bisotê', 'Incolor', 140, 27, 12],
  ['Fumê', 6, 'Lapidado', 'Fumê', 210, 7.1, 10],
  ['Bronze', 8, 'Bisotê', 'Bronze', 265, 18.5, null],
] as const

const glasses = rows.map(([name, thicknessMm, finish, color, pricePerSquareMeter], index) => ({
  id: `g${index}`, name, thicknessMm, finish, color, pricePerSquareMeter, active: true, createdAt: now, updatedAt: now,
}))

const inventory = rows.map(([glassName, thicknessMm, finish, color, , area, minimum], index) => ({
  glassId: `g${index}`, glassName, thicknessMm, finish, color, glassActive: true,
  availableAreaM2: area, minimumAreaM2: minimum,
  status: minimum === null ? 'UNCONFIGURED' : area <= minimum ? 'LOW' : 'OK',
}))

const sheets = (glassId: string) => [
  { id: `${glassId}-s1`, glassId, originalWidthMm: 3000, originalHeightMm: 2000, originalAreaM2: 6,
    remainingAreaM2: 6, status: 'AVAILABLE', createdAt: now, updatedAt: now },
  { id: `${glassId}-s2`, glassId, originalWidthMm: 3000, originalHeightMm: 2000, originalAreaM2: 6,
    remainingAreaM2: 3.4, status: 'AVAILABLE', createdAt: now, updatedAt: now },
]

const movements = (glassId: string) => [
  { id: 'm1', glassSheetId: `${glassId}-s2`, movementType: 'MANUAL_CUT', previousRemainingAreaM2: 6,
    resultingRemainingAreaM2: 3.4, pieceWidthMm: 1500, pieceHeightMm: 1600, pieceAreaM2: 2.4,
    lossAreaM2: 0.2, notes: 'Janela da cozinha', performedByUserId: 'u1', createdAt: now },
]

const kit = (id: string, name: string, color: string, price: number, parts: [string, number][]) => ({
  id, name, color, price, createdAt: now, updatedAt: now,
  components: parts.map(([partName, quantity]) => ({ name: partName, quantity, notes: null })),
})
const kits = [
  kit('k1', 'Box de banheiro', 'Incolor', 890, [['Vidro 8 mm', 2], ['Roldana', 4], ['Puxador', 1]]),
  kit('k2', 'Porta de correr', 'Fumê', 1640, [['Vidro 10 mm', 2], ['Trilho', 1], ['Fechadura', 1]]),
  kit('k3', 'Guarda-corpo', 'Verde', 2300, [['Vidro laminado', 3], ['Fixador', 8], ['Corrimão', 1]]),
]

const page = <T>(content: T[]) => ({ content, totalElements: content.length, totalPages: 1, number: 0, size: 100 })
const byId = <T extends { id: string }>(list: T[], id: string) => list.find((item) => item.id === id)

function read(path: string): unknown {
  if (path === '/api/v1/auth/configuration') return { googleEnabled: false }
  const parts = path.replace('/api/v1/', '').split('/')
  if (parts[0] === 'users') return parts[1] ? byId(users, parts[1]) : page(users)
  if (parts[0] === 'access-profiles') return page(profiles)
  if (parts[0] === 'glasses') return parts[1] ? byId(glasses, parts[1]) : page(glasses)
  if (parts[0] === 'kits') return parts[1] ? byId(kits, parts[1]) : page(kits)
  if (parts[0] === 'inventory') {
    const [, , glassId, detail] = parts
    if (!glassId) return page(inventory)
    if (glassId === 'alerts') return inventory.filter((item) => item.status === 'LOW')
    if (detail === 'sheets') return page(sheets(glassId))
    if (detail === 'movements') return page(movements(glassId))
    return inventory.find((item) => item.glassId === glassId)
  }
  return undefined
}

export function demoApi(): Plugin {
  let loggedIn = true
  return {
    name: 'glazr-demo-api',
    apply: 'serve',
    configureServer(server) {
      server.middlewares.use((request, response, next) => {
        const path = (request.url ?? '').split('?')[0]
        if (!path.startsWith('/api/v1/')) return next()

        const send = (status: number, body?: unknown) => {
          response.writeHead(status, { 'content-type': 'application/json' })
          response.end(body === undefined ? undefined : JSON.stringify(body))
        }
        const problem = (status: number, code: string, detail: string) =>
          send(status, { status, code, title: detail, detail, instance: path, timestamp: now })

        if (path === '/api/v1/auth/csrf') return send(200, { headerName: 'X-XSRF-TOKEN', parameterName: '_csrf', token: 'demo' })
        if (path === '/api/v1/auth/login') { loggedIn = true; return send(200, me) }
        if (path === '/api/v1/auth/logout') { loggedIn = false; return send(204) }
        if (path === '/api/v1/auth/me') {
          return loggedIn ? send(200, me) : problem(401, 'AUTHENTICATION_REQUIRED', 'Autenticação necessária')
        }
        if (request.method !== 'GET') return problem(409, 'DEMO_READ_ONLY', 'Modo demonstração: nada é salvo.')

        const body = read(path)
        return body === undefined ? problem(404, 'NOT_FOUND', 'Não encontrado') : send(200, body)
      })
    },
  }
}
