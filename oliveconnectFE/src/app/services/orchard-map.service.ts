import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import {
  OrchardMapItem,
  OrchardMapSearchFilters,
  OrchardMapStatistics,
} from '../models/orchard-map.model';
import { environment } from '../../environments/environment';

@Injectable({ providedIn: 'root' })
export class OrchardMapService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = environment.apiUrl + '/api/orchards/map';

  findAll(): Observable<OrchardMapItem[]> {
    return this.http.get<OrchardMapItem[]>(this.apiUrl);
  }

  findById(id: string): Observable<OrchardMapItem> {
    return this.http.get<OrchardMapItem>(`${this.apiUrl}/${id}`);
  }

  statistics(): Observable<OrchardMapStatistics> {
    return this.http.get<OrchardMapStatistics>(`${this.apiUrl}/statistics`);
  }

  search(filters: OrchardMapSearchFilters): Observable<OrchardMapItem[]> {
    let params = new HttpParams();
    for (const [key, value] of Object.entries(filters)) {
      if (value !== undefined && value !== '') {
        params = params.set(key, String(value));
      }
    }
    return this.http.get<OrchardMapItem[]>(`${this.apiUrl}/search`, { params });
  }
}
