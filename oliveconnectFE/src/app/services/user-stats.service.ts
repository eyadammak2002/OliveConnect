import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { API_BASE_URL } from '../api.config';
import { StatsQuery } from '../models/admin-stats.model';
import { UserStats } from '../models/user-stats.model';

/** Statistiques du compte connecté : le périmètre est déterminé côté serveur à partir du jeton. */
@Injectable({ providedIn: 'root' })
export class UserStatsService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = `${API_BASE_URL}/api/stats/me`;

  load(query: StatsQuery): Observable<UserStats> {
    let params = new HttpParams().set('period', query.period);
    if (query.period === 'custom' && query.from && query.to) params = params.set('from', query.from).set('to', query.to);
    if (query.granularity) params = params.set('granularity', query.granularity.toLowerCase());
    if (query.millId) params = params.set('millId', query.millId);
    return this.http.get<UserStats>(this.apiUrl, { params });
  }
}
