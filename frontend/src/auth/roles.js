export const ROLES = Object.freeze({
  SYSTEM_ADMIN: 'SYSTEM_ADMIN',
  ON_CALL_ENGINEER: 'ON_CALL_ENGINEER',
  SUPERVISOR: 'SUPERVISOR',
})

/** Kullanıcının rollerinden en az biri izinliyse true. `allowed` boşsa her giriş yapmış kullanıcı. */
export function hasAnyRole(user, allowed) {
  if (!user) return false
  if (!allowed || allowed.length === 0) return true
  return user.roles.some((role) => allowed.includes(role))
}
