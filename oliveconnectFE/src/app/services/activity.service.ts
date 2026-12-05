import { API_BASE_URL } from '../api.config';
import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import {
  Assignee, BusinessEvent, CollectionSummary, Incident, IncidentUpdate,
} from '../models/activity.model';

/** Historique des événements métier, indicateurs de collecte et suivi des incidents terrain. */
@Injectable({ providedIn: 'root' })
export class ActivityService {
  private readonly http = inject(HttpClient);
  private readonly eventsUrl = `${API_BASE_URL}/api/business-events`;
  private readonly incidentsUrl = `${API_BASE_URL}/api/incidents`;

  recent(limit = 30): Observable<BusinessEvent[]> {
    return this.http.get<BusinessEvent[]>(`${this.eventsUrl}/recent`, { params: new HttpParams().set('limit', limit) });
  }

  /** Chronologie d'un objet (demande, tournée, verger, incident…) et des objets qui lui sont liés. */
  timeline(entityId: string): Observable<BusinessEvent[]> {
    return this.http.get<BusinessEvent[]>(`${this.eventsUrl}/entity/${entityId}`);
  }

  summary(): Observable<CollectionSummary> {
    return this.http.get<CollectionSummary>(`${this.eventsUrl}/summary`);
  }

  incidents(): Observable<Incident[]> {
    return this.http.get<Incident[]>(this.incidentsUrl);
  }

  assignees(): Observable<Assignee[]> {
    return this.http.get<Assignee[]>(`${this.incidentsUrl}/assignees`);
  }

  /** Signalement d'un incident sur une livraison (responsable du pressoir). */
  reportIncident(req: { tourId: string; type: string; priority: string; description: string }): Observable<Incident> {
    return this.http.post<Incident>(this.incidentsUrl, req);
  }

  updateIncident(id: string, change: IncidentUpdate): Observable<Incident> {
    return this.http.patch<Incident>(`${this.incidentsUrl}/${id}`, change);
  }
}
