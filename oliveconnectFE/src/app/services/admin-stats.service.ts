import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { AdminStats, StatsQuery } from '../models/admin-stats.model';

@Injectable({ providedIn: 'root' })
export class AdminStatsService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = 'http://localhost:8080/api/admin/stats';

  load(query: StatsQuery): Observable<AdminStats> {
    let params = new HttpParams().set('period', query.period);
    if (query.period === 'custom' && query.from && query.to) params = params.set('from', query.from).set('to', query.to);
    if (query.granularity) params = params.set('granularity', query.granularity.toLowerCase());
    if (query.millId) params = params.set('millId', query.millId);
    return this.http.get<AdminStats>(this.apiUrl, { params });
  }
}
