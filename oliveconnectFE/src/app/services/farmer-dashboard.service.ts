import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { FarmerDashboard } from '../models/orchard.model';
import { environment } from '../../environments/environment';

@Injectable({ providedIn: 'root' })
export class FarmerDashboardService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = environment.apiUrl + '/api/dashboard/farmer';

  find(): Observable<FarmerDashboard> {
    return this.http.get<FarmerDashboard>(this.apiUrl);
  }
}
