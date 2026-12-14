import { expect, it } from 'vitest'
import { selectableProfiles } from './profile-options'

it('oferece perfis padrão ativos e preserva o personalizado já atribuído na edição', () => {
  const profiles = [
    { id: '1', name: 'vendedor', active: true },
    { id: '2', name: 'Supervisor', active: true },
    { id: '3', name: 'Operador', active: true },
    { id: '4', name: 'ADMINISTRADOR', active: false },
  ]

  expect(selectableProfiles(profiles)).toEqual([profiles[0]])
  expect(selectableProfiles(profiles, ['2', '4'])).toEqual([profiles[0], profiles[1]])
})
