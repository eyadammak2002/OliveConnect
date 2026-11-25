import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { OliveVarietyOption, Orchard, OrchardRequest } from '../models/orchard.model';

@Injectable({ providedIn: 'root' })
export class OrchardService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = 'http://localhost:8080/api/orchards';

  findMine(): Observable<Orchard[]> {
    return this.http.get<Orchard[]>(this.apiUrl);
  }

  findOne(id: string): Observable<Orchard> {
    return this.http.get<Orchard>(`${this.apiUrl}/${id}`);
  }

  findOliveVarieties(): Observable<OliveVarietyOption[]> {
    return this.http.get<OliveVarietyOption[]>('http://localhost:8080/api/olive-varieties/active');
  }

  create(request: OrchardRequest): Observable<Orchard> {
    return this.http.post<Orchard>(this.apiUrl, request);
  }

  update(id: string, request: OrchardRequest): Observable<Orchard> {
    return this.http.put<Orchard>(`${this.apiUrl}/${id}`, request);
  }

  delete(id: string): Observable<void> {
    return this.http.delete<void>(`${this.apiUrl}/${id}`);
  }
}
