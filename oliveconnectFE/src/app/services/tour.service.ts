import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { TeamLeader, Tour, TourSubmission } from '../models/tour.model';

@Injectable({ providedIn: 'root' })
export class TourService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = 'http://localhost:8080/api/tours';

  findAll(): Observable<Tour[]> { return this.http.get<Tour[]>(this.apiUrl); }
  findMine(): Observable<Tour[]> { return this.http.get<Tour[]>(`${this.apiUrl}/my`); }
  findTeamLeaders(): Observable<TeamLeader[]> { return this.http.get<TeamLeader[]>(`${this.apiUrl}/team-leaders`); }
  create(request: TourSubmission): Observable<Tour> { return this.http.post<Tour>(this.apiUrl, request); }
  update(id: string, request: TourSubmission): Observable<Tour> {
    return this.http.put<Tour>(`${this.apiUrl}/${id}`, request);
  }
  cancel(id: string): Observable<void> { return this.http.patch<void>(`${this.apiUrl}/${id}/cancel`, {}); }
  start(id: string): Observable<Tour> { return this.http.patch<Tour>(`${this.apiUrl}/${id}/start`, {}); }
  complete(id: string, harvestedQuantityKg: number, notes: string | null): Observable<Tour> {
    return this.http.patch<Tour>(`${this.apiUrl}/${id}/complete`, { harvestedQuantityKg, notes });
  }
}