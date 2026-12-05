export interface BusinessEvent {
  eventId: string;
  createdAt: string;
  entityType: 'HARVEST_REQUEST' | 'TOUR' | 'ORCHARD' | 'INCIDENT' | 'RECEIPT' | 'RESOURCE' | 'MILL';
  entityId: string;
  eventType: string;
  oldStatus: string | null;
  newStatus: string | null;
  actorId: string | null;
  actorRole: string | null;
  actorName: string | null;
  title: string;
  description: string;
  referenceId: string | null;
  metadata: Record<string, string>;
}

export interface CollectionSummary {
  newRequests: number;
  urgentRequests: number;
  modifiedRequests7d: number;
  cancelledRequests7d: number;
  toursPlanned: number;
  toursInProgress: number;
  toursCompleted: number;
  harvestedKg: number;
  orchardsCompleted: number;
  orchardsInProgressTours: number;
  openIncidents: number;
  deliveriesPending: number;
  deliveriesReceived: number;
  generatedAt: string;
}

export type IncidentStatus = 'OPEN' | 'IN_PROGRESS' | 'RESOLVED' | 'CLOSED';
export type IncidentPriority = 'LOW' | 'MEDIUM' | 'HIGH';

export interface Incident {
  id: string;
  createdAt: string;
  updatedAt: string | null;
  tourId: string;
  tourDate: string | null;
  requestId: string | null;
  orchardName: string | null;
  reportedBy: string | null;
  reportedByName: string | null;
  type: string;
  priority: IncidentPriority;
  status: IncidentStatus;
  description: string;
  assigneeId: string | null;
  assigneeName: string | null;
  resolutionNote: string | null;
}

export interface IncidentUpdate {
  status?: IncidentStatus;
  priority?: IncidentPriority;
  assigneeId?: string;
  resolutionNote?: string;
}

export interface Assignee {
  id: string;
  fullName: string;
  role: string;
}
