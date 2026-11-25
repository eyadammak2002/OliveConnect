
export interface Tractor {
  id: string;
  reference: string;
  brand: string;
  model: string;
  registrationNumber: string | null;
  available: boolean;
  createdAt: string;
}

export interface TractorRequest {
  reference: string;
  brand: string;
  model: string;
  registrationNumber: string;
  available: boolean;
}
