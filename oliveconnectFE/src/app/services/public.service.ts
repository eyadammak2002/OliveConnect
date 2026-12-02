import { API_BASE_URL } from '../api.config';
import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { PublicOrchard, PublicStats } from '../models/public-orchard.model';

@Injectable({ providedIn: 'root' })
export class PublicService {
  private readonly http = inject(HttpClient);

  findOrchards(): Observable<PublicOrchard[]> {
    return this.http.get<PublicOrchard[]>(`${API_BASE_URL}/api/public/orchards`);
  }

  stats(): Observable<PublicStats> {
    return this.http.get<PublicStats>(`${API_BASE_URL}/api/public/stats`);
  }
}
