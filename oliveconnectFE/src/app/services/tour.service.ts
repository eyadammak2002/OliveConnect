import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import {
  CalendarDaySummary, OptimizedRoute, PlanningContext, TeamLeader, Tour, TourSubmission,
} from '../models/tour.model';
import { environment } from '../../environments/environment';

@Injectable({ providedIn: 'root' })
export class TourService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = environment.apiUrl + '/api/tours';

  findAll(): Observable<Tour[]> { return this.http.get<Tour[]>(this.apiUrl); }
  findMine(): Observable<Tour[]> { return this.http.get<Tour[]>(`${this.apiUrl}/my`); }
  /** month au format YYYY-MM. */
  calendarSummary(month: string, excludeTourId: string | null = null): Observable<CalendarDaySummary[]> {
    let params = new HttpParams().set('month', month);
    if (excludeTourId) params = params.set('excludeTourId', excludeTourId);
    return this.http.get<CalendarDaySummary[]>(`${this.apiUrl}/calendar-summary`, { params });
  }
  /** date au format YYYY-MM-DD. */
  planningContext(date: string, excludeTourId: string | null = null): Observable<PlanningContext> {
    let params = new HttpParams().set('date', date);
    if (excludeTourId) params = params.set('excludeTourId', excludeTourId);
    return this.http.get<PlanningContext>(`${this.apiUrl}/planning-context`, { params });
  }
  optimizeRoute(requestIds: string[], pressoirId: string): Observable<OptimizedRoute> {
    return this.http.post<OptimizedRoute>(`${this.apiUrl}/optimize-route`, { requestIds, pressoirId });
  }
  findTeamLeaders(): Observable<TeamLeader[]> { return this.http.get<TeamLeader[]>(`${this.apiUrl}/team-leaders`); }
  create(request: TourSubmission): Observable<Tour> { return this.http.post<Tour>(this.apiUrl, request); }
  update(id: string, request: TourSubmission): Observable<Tour> {
    return this.http.put<Tour>(`${this.apiUrl}/${id}`, request);
  }
  cancel(id: string): Observable<void> { return this.http.patch<void>(`${this.apiUrl}/${id}/cancel`, {}); }
  start(id: string): Observable<Tour> { return this.http.patch<Tour>(`${this.apiUrl}/${id}/start`, {}); }
  /** Chef d'équipe : quantité cumulée récoltée sur une étape (demande) d'une tournée en cours. */
  recordStopHarvest(tourId: string, requestId: string, harvestedQuantityKg: number, completed: boolean): Observable<Tour> {
    return this.http.patch<Tour>(`${this.apiUrl}/${tourId}/stops/${requestId}/harvest`, { harvestedQuantityKg, completed });
  }
  /** Chef d'équipe : incident terrain transmis aux responsables de collecte. */
  reportIncident(tourId: string, incident: { type: string; requestId: string | null; priority: string; description: string }): Observable<void> {
    return this.http.post<void>(`${this.apiUrl}/${tourId}/incidents`, incident);
  }
  complete(id: string, harvestedQuantityKg: number, notes: string | null): Observable<Tour> {
    return this.http.patch<Tour>(`${this.apiUrl}/${id}/complete`, { harvestedQuantityKg, notes });
  }
}