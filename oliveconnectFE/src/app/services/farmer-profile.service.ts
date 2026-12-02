import { API_BASE_URL } from '../api.config';
import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { FarmerProfile, FarmerProfileRequest } from '../models/farmer-profile.model';

@Injectable({ providedIn: 'root' })
export class FarmerProfileService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = `${API_BASE_URL}/api/farmers`;

  findMine(): Observable<FarmerProfile> {
    return this.http.get<FarmerProfile>(`${this.apiUrl}/me`);
  }

  updateMine(request: FarmerProfileRequest): Observable<FarmerProfile> {
    return this.http.put<FarmerProfile>(`${this.apiUrl}/me`, request);
  }

  findAll(): Observable<FarmerProfile[]> {
    return this.http.get<FarmerProfile[]>(this.apiUrl);
  }

  update(farmerId: string, request: FarmerProfileRequest): Observable<FarmerProfile> {
    return this.http.put<FarmerProfile>(`${this.apiUrl}/${farmerId}`, request);
  }
}
