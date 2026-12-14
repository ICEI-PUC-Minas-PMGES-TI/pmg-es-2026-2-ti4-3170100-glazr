import { expect, it } from 'vitest'
import { deliveryLabel } from './delivery-status'

it.each([
  [null, 'na fila'],
  ['PENDING', 'na fila'],
  ['SENT', 'enviado'],
  ['FAILED', 'falhou'],
  ['UNKNOWN', 'UNKNOWN'],
] as const)('interpreta o status de entrega %s como %s', (status, expected) => {
  expect(deliveryLabel(status)).toBe(expected)
})
