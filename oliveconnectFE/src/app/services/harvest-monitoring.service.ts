import { API_BASE_URL } from '../api.config';
import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { HarvestGranularity, HarvestMonitoring } from '../models/harvest-monitoring.model';

@Injectable({ providedIn: 'root' })
export class HarvestMonitoringService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = `${API_BASE_URL}/api/harvest-monitoring`;

  /** Dates incluses au format YYYY-MM-DD ; granularité choisie par le serveur si absente. */
  load(from: string, to: string, granularity: HarvestGranularity | null = null): Observable<HarvestMonitoring> {
    let params = new HttpParams().set('from', from).set('to', to);
    if (granularity) params = params.set('granularity', granularity);
    return this.http.get<HarvestMonitoring>(this.apiUrl, { params });
  }
}
