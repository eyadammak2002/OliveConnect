export type EquipmentType = 'NET' | 'SHAKER';

export interface Equipment {
  id: string;
  type: EquipmentType;
  reference: string;
  quantity: number;
  lowStockThreshold: number;
  lowStock: boolean;
  lastRestockedAt: string | null;
  createdAt: string;
}

export interface EquipmentRequest {
  type: EquipmentType;
  reference: string;
  quantity: number;
  lowStockThreshold: number;
}

export interface EquipmentRestockRequest {
  quantity: number;
}
