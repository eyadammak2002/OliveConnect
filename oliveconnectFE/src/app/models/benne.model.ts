export type BenneType =
  | 'Benne à olives'
  | 'Benne agricole standard'
  | 'Benne basculante'
  | 'Benne à fond ouvrant'
  | 'Benne à ridelles';

export const BENNE_TYPES: BenneType[] = [
  'Benne à olives',
  'Benne agricole standard',
  'Benne basculante',
  'Benne à fond ouvrant',
  'Benne à ridelles'
];

export interface Benne {
  id: string;
  reference: string;
  type: BenneType;
  capacity: number;
  registrationNumber: string | null;
  available: boolean;
  createdAt: string;
}

export interface BenneRequest {
  reference: string;
  type: BenneType;
  capacity: number;
  registrationNumber?: string | null;
  available?: boolean | null;
}