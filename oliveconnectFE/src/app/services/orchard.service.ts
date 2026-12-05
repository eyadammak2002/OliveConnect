import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { OliveVarietyOption, Orchard, OrchardRequest } from '../models/orchard.model';
import { environment } from '../../environments/environment';

@Injectable({ providedIn: 'root' })
export class OrchardService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = environment.apiUrl + '/api/orchards';

  findMine(): Observable<Orchard[]> {
    return this.http.get<Orchard[]>(this.apiUrl);
  }

  findOne(id: string): Observable<Orchard> {
    return this.http.get<Orchard>(`${this.apiUrl}/${id}`);
  }

  findOliveVarieties(): Observable<OliveVarietyOption[]> {
    return this.http.get<OliveVarietyOption[]>(environment.apiUrl + '/api/olive-varieties/active');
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
