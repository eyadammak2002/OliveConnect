export type AgriculturalStatus = 'OWNER' | 'OPERATOR';

export interface FarmerProfile {
  userId: string;
  email: string;
  fullName: string;
  firstName: string | null;
  lastName: string | null;
  phone: string | null;
  agriculturalStatus: AgriculturalStatus | null;
  farmName: string | null;
  governorate: string | null;
  delegation: string | null;
  farmAddress: string | null;
  totalAreaHectares: number | null;
  orchardCount: number | null;
  oliveVarieties: string | null;
  oliveTreeCount: number | null;
  updatedAt: string | null;
}

export interface FarmerProfileRequest {
  firstName: string;
  lastName: string;
  phone: string;
  agriculturalStatus: AgriculturalStatus;
  farmName: string;
  governorate: string;
  delegation: string;
  farmAddress: string;
  totalAreaHectares: number;
  orchardCount: number;
  oliveVarieties: string;
  oliveTreeCount: number;
}
