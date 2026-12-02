import { API_BASE_URL } from '../api.config';
import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { OrchardWeather, WeatherBundle } from '../models/weather.model';

@Injectable({ providedIn: 'root' })
export class WeatherService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = `${API_BASE_URL}/api/weather`;

  current(orchardId: string): Observable<WeatherBundle> {
    return this.http.get<WeatherBundle>(`${this.apiUrl}/current/${orchardId}`);
  }

  refresh(orchardId: string): Observable<WeatherBundle> {
    return this.http.post<WeatherBundle>(`${this.apiUrl}/refresh/${orchardId}`, {});
  }

  map(farmerId: string): Observable<OrchardWeather[]> {
    return this.http.get<OrchardWeather[]>(`${this.apiUrl}/map/${farmerId}`);
  }
}
