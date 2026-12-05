import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { SeasonalWorker, SeasonalWorkerRequest } from '../models/worker.model';
import { environment } from '../../environments/environment';

@Injectable({ providedIn: 'root' })
export class WorkerService {
  private http = inject(HttpClient);
  private apiUrl = environment.apiUrl + '/api/workers';

  findAll(): Observable<SeasonalWorker[]> {
    return this.http.get<SeasonalWorker[]>(this.apiUrl);
  }

  findById(id: string): Observable<SeasonalWorker> {
    return this.http.get<SeasonalWorker>(`${this.apiUrl}/${id}`);
  }

  create(req: SeasonalWorkerRequest): Observable<SeasonalWorker> {
    return this.http.post<SeasonalWorker>(this.apiUrl, req);
  }

  update(id: string, req: SeasonalWorkerRequest): Observable<SeasonalWorker> {
    return this.http.put<SeasonalWorker>(`${this.apiUrl}/${id}`, req);
  }

  delete(id: string): Observable<void> {
    return this.http.delete<void>(`${this.apiUrl}/${id}`);
  }
}
