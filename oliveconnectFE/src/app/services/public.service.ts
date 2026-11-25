import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { PublicOrchard } from '../models/public-orchard.model';

@Injectable({ providedIn: 'root' })
export class PublicService {
  private readonly http = inject(HttpClient);

  findOrchards(): Observable<PublicOrchard[]> {
    return this.http.get<PublicOrchard[]>('http://localhost:8080/api/public/orchards');
  }
}
