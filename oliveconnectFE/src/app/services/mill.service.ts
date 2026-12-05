import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { Mill, MillDaySummary, MillRequest, PressoirOverview, PressoirReceptionRequest, ReceiptUpdateRequest } from '../models/mill.model';
import { environment } from '../../environments/environment';

@Injectable({ providedIn: 'root' })
export class MillService {
  private http = inject(HttpClient);
  private apiUrl = environment.apiUrl + '/api/mills';

  /** Liste des pressoirs avec leurs tournées affectées. */
  overview(): Observable<PressoirOverview[]> {
    return this.http.get<PressoirOverview[]>(`${this.apiUrl}/overview`);
  }

  /** Réception d'une tournée : pesée réelle, qualité et capacité restante. */
  /** Correction, validation, refus ou clôture de la réception d'une tournée. */
  updateReceipt(tourId: string, req: ReceiptUpdateRequest): Observable<unknown> {
    return this.http.patch(`${environment.apiUrl}/api/receipts/by-tour/${tourId}`, req);
  }

  receiveTour(tourId: string, req: PressoirReceptionRequest): Observable<unknown> {
    return this.http.patch(`${environment.apiUrl}/api/tours/${tourId}/pressoir-reception`, req);
  }

  findAll(): Observable<Mill[]> {
    return this.http.get<Mill[]>(this.apiUrl);
  }

  create(req: MillRequest): Observable<Mill> {
    return this.http.post<Mill>(this.apiUrl, req);
  }

  update(id: string, req: MillRequest): Observable<Mill> {
    return this.http.put<Mill>(`${this.apiUrl}/${id}`, req);
  }

  updateCapacity(id: string, availableCapacityKg: number): Observable<Mill> {
    return this.http.put<Mill>(`${this.apiUrl}/${id}/capacity`, { availableCapacityKg });
  }

  summary(id: string, date: string): Observable<MillDaySummary> {
    return this.http.get<MillDaySummary>(`${this.apiUrl}/${id}/summary`, {
      params: new HttpParams().set('date', date),
    });
  }
}