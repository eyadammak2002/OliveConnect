import { Role, User } from './user.model';

export interface AuthUser extends Omit<Pick<User, 'id' | 'email' | 'fullName' | 'role'>, 'role'> {
  role: Role;
  /** Langue préférée enregistrée sur le compte (fr / en), null si jamais choisie. */
  language?: string | null;
}

export interface LoginRequest {
  email: string;
  password: string;
}

export interface AuthResponse {
  token: string;
  user: AuthUser;
}

export interface AcceptInvitationRequest {
  token: string;
  password: string;
}

export interface RegistrationRequestSubmission {
  email: string;
  firstName: string;
  lastName: string;
  phone: string;
  agriculturalStatus: 'OWNER' | 'OPERATOR';
  farmName: string;
  governorate: string;
  delegation: string;
  farmAddress: string;
  totalAreaHectares: number;
  orchardCount: number;
  oliveVarieties: string;
  oliveTreeCount: number;
}

export interface MessageResponse {
  message: string;
}

export type UserRole = Role;
