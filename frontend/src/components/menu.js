import { ROLES } from '../auth/roles'

const { SYSTEM_ADMIN: SA, SUPERVISOR: SUP } = ROLES

// Sol menü sırası ve erişim (PRD 10.2, UI-1). `roles` boşsa tüm panel kullanıcıları.
export const MENU = [
  { to: '/olaylar', key: 'menu.incidents', icon: 'Siren', roles: [] },
  { to: '/nobet', key: 'menu.oncall', icon: 'CalendarClock', roles: [] },
  { to: '/gecmis', key: 'menu.history', icon: 'History', roles: [SA, SUP] },
  { to: '/servisler', key: 'menu.services', icon: 'Server', roles: [SA] },
  { to: '/ekipler', key: 'menu.teams', icon: 'Users', roles: [SA] },
  { to: '/kullanicilar', key: 'menu.users', icon: 'UserCog', roles: [SA] },
  { to: '/hesabim', key: 'menu.account', icon: 'CircleUser', roles: [] },
]
