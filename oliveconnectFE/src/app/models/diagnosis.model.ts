export type DiagnosisImageType = 'LEAF' | 'BRANCH' | 'FRUIT';
export type DiagnosisStatus = 'DETECTED' | 'NO_DETECTION' | 'UNCERTAIN';

export interface DiagnosisDetection {
  diseaseName: string;
  confidence: number;
  x: number;
  y: number;
  width: number;
  height: number;
}

export interface Diagnosis {
  id: string;
  orchardId: string;
  orchardName: string;
  imageType: DiagnosisImageType;
  diseaseName: string | null;
  confidence: number | null;
  detectionCount: number;
  imageWidth: number;
  imageHeight: number;
  status: DiagnosisStatus;
  detections: DiagnosisDetection[];
  description: string;
  symptoms: string[];
  recommendations: string[];
  message: string;
  confidenceThreshold: number;
  createdAt: string;
  imageUrl: string;
  disclaimer: string;
}

export interface DiagnosisPage {
  items: Diagnosis[];
  page: number;
  size: number;
  totalItems: number;
  totalPages: number;
}
