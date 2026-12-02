import { API_BASE_URL } from '../api.config';
import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { OliveVariety, OliveVarietyRequest } from '../models/olive-variety.model';

@Injectable({ providedIn: 'root' })
export class OliveVarietyService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = `${API_BASE_URL}/api/olive-varieties`;

  findAll(): Observable<OliveVariety[]> {
    return this.http.get<OliveVariety[]>(this.apiUrl);
  }

  findActive(): Observable<OliveVariety[]> {
    return this.http.get<OliveVariety[]>(`${this.apiUrl}/active`);
  }

  create(request: OliveVarietyRequest): Observable<OliveVariety> {
    return this.http.post<OliveVariety>(this.apiUrl, request);
  }

  update(id: string, request: OliveVarietyRequest): Observable<OliveVariety> {
    return this.http.put<OliveVariety>(`${this.apiUrl}/${id}`, request);
  }
}
