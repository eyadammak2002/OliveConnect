import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { HarvestRequest, HarvestRequestSubmission, DayAvailability, DaySlot } from '../models/harvest-request.model';
import { environment } from '../../environments/environment';

@Injectable({ providedIn: 'root' })
export class HarvestRequestService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = environment.apiUrl + '/api/harvest-requests';

  findMine(): Observable<HarvestRequest[]> {
    return this.http.get<HarvestRequest[]>(`${this.apiUrl}/my`);
  }

  findQueue(status?: string, type?: string): Observable<HarvestRequest[]> {
    const params: Record<string, string> = {};
    if (status) params['status'] = status;
    if (type) params['type'] = type;
    return this.http.get<HarvestRequest[]>(this.apiUrl, { params });
  }

  /** Créneaux libres (08:00-17:00) par jour du mois, format YYYY-MM. */
  availability(month: string): Observable<DayAvailability[]> {
    return this.http.get<DayAvailability[]>(`${this.apiUrl}/availability`, { params: { month } });
  }

  /** Emploi du temps d'une journée, format YYYY-MM-DD. */
  daySchedule(date: string): Observable<DaySlot[]> {
    return this.http.get<DaySlot[]>(`${this.apiUrl}/day-schedule`, { params: { date } });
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
