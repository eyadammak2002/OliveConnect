import { API_BASE_URL } from '../api.config';
import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { FarmerDashboard } from '../models/orchard.model';

@Injectable({ providedIn: 'root' })
export class FarmerDashboardService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = `${API_BASE_URL}/api/dashboard/farmer`;

  find(): Observable<FarmerDashboard> {
    return this.http.get<FarmerDashboard>(this.apiUrl);
  }
}
