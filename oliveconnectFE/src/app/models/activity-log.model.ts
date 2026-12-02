import { HarvestGranularity } from './harvest-monitoring.model';

/** Réponse de GET /api/admin/activity-log (historique des événements métier, lecture seule). */
export type ActivityPeriodKey = '7d' | '30d' | '90d' | '1y';

export interface ActivityLogQuery {
  period: ActivityPeriodKey;
  category?: string | null;
  actorId?: string | null;
  role?: string | null;
  important?: boolean | null;
  q?: string | null;
  page: number;
  size: number;
}

export interface ActivityPeriod {
  key: string;
  from: string;
  to: string;
  previousFrom: string;
  previousTo: string;
  granularity: HarvestGranularity;
  /** Volume maximal atteint : les chiffres portent sur les événements les plus récents. */
  truncated: boolean;
  generatedAt: string;
}

export interface ActivityKpis {
  total: number;
  previousTotal: number | null;
  totalVariation: number | null;
  activeUsers: number;
  previousActiveUsers: number | null;
  activeUsersVariation: number | null;
  important: number;
  previousImportant: number | null;
  importantVariation: number | null;
  lastActivityAt: string | null;
  lastActivityTitle: string | null;
  lastActivityActor: string | null;
}

export interface ActivityPoint {
  from: string;
  to: string;
  count: number;
  important: number;
}

export interface ActivityCategory {
  key: string;
  label: string;
  count: number;
  percent: number;
}

export interface ActivityUser {
  actorId: string;
  name: string | null;
  role: string | null;
  count: number;
  sharePercent: number;
}

export interface ActivityEvent {
  eventId: string;
  createdAt: string;
  category: string;
  categoryLabel: string;
  eventType: string;
  title: string | null;
  description: string | null;
  actorId: string | null;
  actorName: string | null;
  actorRole: string | null;
  entityType: string | null;
  entityId: string | null;
  referenceId: string | null;
  oldStatus: string | null;
  newStatus: string | null;
  important: boolean;
  metadata: Record<string, string>;
}

export interface ActivityOption {
  value: string;
  label: string | null;
  count: number;
}

export interface ActivityLog {
  period: ActivityPeriod;
  kpis: ActivityKpis;
  timeline: ActivityPoint[];
  categories: ActivityCategory[];
  topUsers: ActivityUser[];
  events: { items: ActivityEvent[]; total: number; page: number; size: number };
  filters: { categories: ActivityOption[]; users: ActivityOption[]; roles: ActivityOption[] };
}
