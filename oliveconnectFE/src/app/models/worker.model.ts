// Nommé SeasonalWorker pour ne pas masquer le type global "Worker" du navigateur.
export interface SeasonalWorker {
  id: string;
  fullName: string;
  phone: string;
  skill: string;
  available: boolean;
  createdAt: string;
}

export interface SeasonalWorkerRequest {
  fullName: string;
  phone: string;
  skill: string;
  available: boolean;
}
