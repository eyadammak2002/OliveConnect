import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { ReceivableTour, Receipt, ReceiptRequest } from '../models/mill.model';
import { environment } from '../../environments/environment';

@Injectable({ providedIn: 'root' })
export class ReceiptService {
  private http = inject(HttpClient);
  private apiUrl = environment.apiUrl + '/api/receipts';

  register(req: ReceiptRequest): Observable<Receipt> {
    return this.http.post<Receipt>(this.apiUrl, req);
  }

  findByMillAndDay(millId: string, date: string): Observable<Receipt[]> {
    return this.http.get<Receipt[]>(this.apiUrl, {
      params: new HttpParams().set('millId', millId).set('date', date),
    });
  }

  findReceivableTours(): Observable<ReceivableTour[]> {
    return this.http.get<ReceivableTour[]>(`${this.apiUrl}/receivable-tours`);
  }
}