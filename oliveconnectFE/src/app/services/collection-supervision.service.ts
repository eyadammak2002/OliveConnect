import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { CollectionSupervision } from '../models/collection-supervision.model';

@Injectable({ providedIn: 'root' })
export class CollectionSupervisionService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = 'http://localhost:8080/api/collection-supervision';

  /** Période glissante de `days` jours se terminant aujourd'hui. */
  load(days: number): Observable<CollectionSupervision> {
    return this.http.get<CollectionSupervision>(this.apiUrl, { params: new HttpParams().set('days', days) });
  }
}
