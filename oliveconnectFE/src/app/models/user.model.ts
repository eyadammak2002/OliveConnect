export type Role =
    | 'ADMIN'
    | 'FARMER'
    | 'COLLECTION_MANAGER'
    | 'TEAM_LEADER'
    | 'LOGISTICS_MANAGER'
    | 'MILL_MANAGER';

export interface User {
  id: string;
  email: string;
  fullName: string;
  role: string;
  createdAt: string;
  enabled?: boolean;
}

export interface UserCreateRequest {
  email: string;
  password: string;
  fullName: string;
  role: Role;
}

export interface UserInvitationRequest {
  email: string;
  fullName: string;
  role: Role;
}

export interface RegistrationRequest {
  email: string;
  fullName: string;
  requestedAt: string;
  status: 'PENDING' | 'APPROVED' | 'REJECTED';
  firstName?: string | null;
  lastName?: string | null;
  phone?: string | null;
  agriculturalStatus?: 'OWNER' | 'OPERATOR' | null;
  farmName?: string | null;
  governorate?: string | null;
  delegation?: string | null;
  farmAddress?: string | null;
  totalAreaHectares?: number | null;
  orchardCount?: number | null;
  oliveVarieties?: string | null;
  oliveTreeCount?: number | null;
  hasSupportingDocument: boolean;
}

export interface UserUpdateRequest {
  fullName: string;
  role: Role;
}