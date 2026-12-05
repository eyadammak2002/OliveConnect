import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { ActivityLog, ActivityLogQuery } from '../models/activity-log.model';
import { API_BASE_URL } from '../api.config';

/** Journal d'activité de l'administrateur (lecture seule). */
@Injectable({ providedIn: 'root' })
export class ActivityLogService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = `${API_BASE_URL}/api/admin/activity-log`;

  load(query: ActivityLogQuery): Observable<ActivityLog> {
    let params = new HttpParams().set('period', query.period).set('page', query.page).set('size', query.size);
    if (query.category) params = params.set('category', query.category);
    if (query.actorId) params = params.set('actorId', query.actorId);
    if (query.role) params = params.set('role', query.role);
    if (query.important !== null && query.important !== undefined) params = params.set('important', query.important);
    if (query.q?.trim()) params = params.set('q', query.q.trim());
    return this.http.get<ActivityLog>(this.apiUrl, { params });
  }
}
