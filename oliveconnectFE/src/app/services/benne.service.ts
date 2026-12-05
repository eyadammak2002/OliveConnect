import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';

import { Benne, BenneRequest } from '../models/benne.model';
import { environment } from '../../environments/environment';

@Injectable({
  providedIn: 'root',
})
export class BenneService {
  private readonly apiUrl = environment.apiUrl + '/api/bennes';

  constructor(private http: HttpClient) {}

  findAll(): Observable<Benne[]> {
    return this.http.get<Benne[]>(this.apiUrl);
  }

  findById(id: string): Observable<Benne> {
    return this.http.get<Benne>(`${this.apiUrl}/${id}`);
  }

  create(request: BenneRequest): Observable<Benne> {
    return this.http.post<Benne>(this.apiUrl, request);
  }

  update(id: string, request: BenneRequest): Observable<Benne> {
    return this.http.put<Benne>(`${this.apiUrl}/${id}`, request);
  }

  delete(id: string): Observable<void> {
    return this.http.delete<void>(`${this.apiUrl}/${id}`);
  }
}