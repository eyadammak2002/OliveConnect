
import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { Tractor, TractorRequest } from '../models/tractor.model';
import { environment } from '../../environments/environment';

@Injectable({ providedIn: 'root' })
export class TractorService {
  private http = inject(HttpClient);
  private apiUrl = environment.apiUrl + '/api/tractors';

  findAll(): Observable<Tractor[]> {
    return this.http.get<Tractor[]>(this.apiUrl);
  }

  findById(id: string): Observable<Tractor> {
    return this.http.get<Tractor>(`${this.apiUrl}/${id}`);
  }

  create(request: TractorRequest): Observable<Tractor> {
    return this.http.post<Tractor>(this.apiUrl, request);
  }

  update(id: string, request: TractorRequest): Observable<Tractor> {
    return this.http.put<Tractor>(`${this.apiUrl}/${id}`, request);
  }

  delete(id: string): Observable<void> {
    return this.http.delete<void>(`${this.apiUrl}/${id}`);
  }
}
