import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { Equipment, EquipmentRequest, EquipmentRestockRequest } from '../models/equipment.model';
import { environment } from '../../environments/environment';

@Injectable({ providedIn: 'root' })
export class EquipmentService {
  private http = inject(HttpClient);
  private apiUrl = environment.apiUrl + '/api/equipment';

  findAll(): Observable<Equipment[]> {
    return this.http.get<Equipment[]>(this.apiUrl);
  }

  create(req: EquipmentRequest): Observable<Equipment> {
    return this.http.post<Equipment>(this.apiUrl, req);
  }

  update(id: string, req: EquipmentRequest): Observable<Equipment> {
    return this.http.put<Equipment>(`${this.apiUrl}/${id}`, req);
  }

  delete(id: string): Observable<void> {
    return this.http.delete<void>(`${this.apiUrl}/${id}`);
  }

  restock(id: string, req: EquipmentRestockRequest): Observable<Equipment> {
    return this.http.post<Equipment>(`${this.apiUrl}/${id}/restock`, req);
  }
}
