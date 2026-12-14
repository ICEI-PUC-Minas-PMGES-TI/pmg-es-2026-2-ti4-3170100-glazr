/** O convite carrega os perfis disponíveis e atribui pelo menos um deles. */
export function canInviteEmployee(permissions: readonly string[] = []) {
  return ['USER_CREATE', 'ACCESS_PROFILE_ASSIGN', 'ACCESS_PROFILE_READ']
    .every((permission) => permissions.includes(permission))
}
