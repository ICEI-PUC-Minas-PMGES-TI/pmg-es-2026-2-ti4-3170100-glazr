import type { AccessProfile } from '../api/users-api'

const STANDARD_PROFILES: Record<string, { title: string; description: string }> = {
  ADMINISTRADOR: {
    title: 'Administrador',
    description: 'Acesso irrestrito a configurações, administração de equipe e catálogo de kits.',
  },
  VENDEDOR: {
    title: 'Vendedor',
    description: 'Acesso a consultas de kits de vidraçaria, produtos e fluxo comercial.',
  },
}

/** Perfis ofertados no formulário: os padrões ativos e os que o funcionário já possui. */
export const selectableProfiles = (profiles: AccessProfile[], assignedIds: string[] = []) =>
  profiles.filter(
    (profile) => profile.active && (profile.name.toUpperCase() in STANDARD_PROFILES || assignedIds.includes(profile.id)),
  )

export const describeProfile = (profile: AccessProfile) =>
  STANDARD_PROFILES[profile.name.toUpperCase()] ?? {
    title: profile.name,
    description: 'Perfil personalizado.',
  }
