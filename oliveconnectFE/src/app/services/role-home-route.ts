import { Role } from '../models/user.model';

const roleHomeRoutes: Record<Role, string> = {
  ADMIN: '/dashboard/admin',
  FARMER: '/dashboard/farmer',
  COLLECTION_MANAGER: '/dashboard/collection',
  TEAM_LEADER: '/team-leader/overview',
  LOGISTICS_MANAGER: '/resources/workers',
  MILL_MANAGER: '/mill',
};

export function roleHomeRoute(role: Role): string {
  return roleHomeRoutes[role];
}
