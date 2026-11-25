export interface OliveVariety {
  code: string;
  label: string;
  active: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface OliveVarietyRequest {
  label: string;
  active: boolean;
}
