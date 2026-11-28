import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { Mill, MillDaySummary, MillRequest } from '../models/mill.model';

@Injectable({ providedIn: 'root' })
export class MillService {
  private http = inject(HttpClient);
  private apiUrl = 'http://localhost:8080/api/mills';

  findAll(): Observable<Mill[]> {
    return this.http.get<Mill[]>(this.apiUrl);
  }

  create(req: MillRequest): Observable<Mill> {
    return this.http.post<Mill>(this.apiUrl, req);
  }

  update(id: string, req: MillRequest): Observable<Mill> {
    return this.http.put<Mill>(`${this.apiUrl}/${id}`, req);
  }

  updateCapacity(id: string, availableCapacityKg: number): Observable<Mill> {
    return this.http.put<Mill>(`${this.apiUrl}/${id}/capacity`, { availableCapacityKg });
  }

  summary(id: string, date: string): Observable<MillDaySummary> {
    return this.http.get<MillDaySummary>(`${this.apiUrl}/${id}/summary`, {
      params: new HttpParams().set('date', date),
    });
  }
}