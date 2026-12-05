import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { Diagnosis, DiagnosisImageType, DiagnosisPage } from '../models/diagnosis.model';
import { environment } from '../../environments/environment';

@Injectable({ providedIn: 'root' })
export class DiagnosisService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = environment.apiUrl + '/api/diagnoses';

  analyze(orchardId: string, imageType: DiagnosisImageType, image: File): Observable<Diagnosis> {
    const formData = new FormData();
    formData.append('orchardId', orchardId);
    formData.append('imageType', imageType);
    formData.append('image', image);
    return this.http.post<Diagnosis>(`${this.apiUrl}/analyze`, formData);
  }

  findMine(filters: {
    orchardId?: string;
    disease?: string;
    fromDate?: string;
    toDate?: string;
    page?: number;
    size?: number;
  } = {}): Observable<DiagnosisPage> {
    let params = new HttpParams();
    Object.entries(filters).forEach(([key, value]) => {
      if (value !== undefined && value !== null && value !== '') {
        params = params.set(key, String(value));
      }
    });
    return this.http.get<DiagnosisPage>(this.apiUrl, { params });
  }

  findOne(id: string): Observable<Diagnosis> {
    return this.http.get<Diagnosis>(`${this.apiUrl}/${id}`);
  }

  findImage(id: string): Observable<Blob> {
    return this.http.get(`${this.apiUrl}/${id}/image`, { responseType: 'blob' });
  }

  delete(id: string): Observable<void> {
    return this.http.delete<void>(`${this.apiUrl}/${id}`);
  }
}
