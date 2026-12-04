import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { PublicOrchard, PublicStats } from '../models/public-orchard.model';
import { environment } from '../../environments/environment';

@Injectable({ providedIn: 'root' })
export class PublicService {
  private readonly http = inject(HttpClient);

  findOrchards(): Observable<PublicOrchard[]> {
    return this.http.get<PublicOrchard[]>(environment.apiUrl + '/api/public/orchards');
  }

  stats(): Observable<PublicStats> {
    return this.http.get<PublicStats>(environment.apiUrl + '/api/public/stats');
  }
}
