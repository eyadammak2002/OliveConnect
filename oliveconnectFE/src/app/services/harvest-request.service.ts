import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { HarvestRequest, HarvestRequestSubmission } from '../models/harvest-request.model';

@Injectable({ providedIn: 'root' })
export class HarvestRequestService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = 'http://localhost:8080/api/harvest-requests';

  findMine(): Observable<HarvestRequest[]> {
    return this.http.get<HarvestRequest[]>(`${this.apiUrl}/my`);
  }

  findQueue(status?: string, type?: string): Observable<HarvestRequest[]> {
    const params: Record<string, string> = {};
    if (status) params['status'] = status;
    if (type) params['type'] = type;
    return this.http.get<HarvestRequest[]>(this.apiUrl, { params });
  }

  findApproved(): Observable<HarvestRequest[]> {
    return this.http.get<HarvestRequest[]>(`${this.apiUrl}/approved`);
  }

  approve(id: string): Observable<HarvestRequest> {
    return this.http.patch<HarvestRequest>(`${this.apiUrl}/${id}/approve`, {});
  }

  reject(id: string, reason: string | null): Observable<HarvestRequest> {
    return this.http.patch<HarvestRequest>(`${this.apiUrl}/${id}/reject`, { reason });
  }

  create(request: HarvestRequestSubmission): Observable<HarvestRequest> {
    return this.http.post<HarvestRequest>(this.apiUrl, request);
  }

  update(id: string, request: HarvestRequestSubmission): Observable<HarvestRequest> {
    return this.http.put<HarvestRequest>(`${this.apiUrl}/${id}`, request);
  }

  cancel(id: string): Observable<HarvestRequest> {
    return this.http.patch<HarvestRequest>(`${this.apiUrl}/${id}/cancel`, {});
  }
}
