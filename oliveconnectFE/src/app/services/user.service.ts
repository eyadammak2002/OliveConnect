import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpResponse } from '@angular/common/http';
import { Observable } from 'rxjs';
import { RegistrationRequest, Role, User, UserCreateRequest, UserUpdateRequest } from '../models/user.model';
import { UserInvitationRequest } from '../models/user.model';
import { MessageResponse } from '../models/auth.model';
import { environment } from '../../environments/environment';

@Injectable({ providedIn: 'root' })
export class UserService {
  private http = inject(HttpClient);
  private apiUrl = environment.apiUrl + '/api/users';

  findAll(): Observable<User[]> {
    return this.http.get<User[]>(this.apiUrl);
  }

  findById(id: string): Observable<User> {
    return this.http.get<User>(`${this.apiUrl}/${id}`);
  }

  create(req: UserCreateRequest): Observable<User> {
    return this.http.post<User>(this.apiUrl, req);
  }

  invite(req: UserInvitationRequest): Observable<User> {
    return this.http.post<User>(`${this.apiUrl}/invitations`, req);
  }

  findPendingRegistrationRequests(): Observable<RegistrationRequest[]> {
    return this.http.get<RegistrationRequest[]>(`${this.apiUrl}/registration-requests`);
  }

  approveRegistration(email: string): Observable<User> {
    return this.http.post<User>(
      `${this.apiUrl}/registration-requests/${encodeURIComponent(email)}/approve`,
      null,
    );
  }

  downloadRegistrationDocument(email: string): Observable<HttpResponse<Blob>> {
    return this.http.get(
      `${this.apiUrl}/registration-requests/${encodeURIComponent(email)}/document`,
      { observe: 'response', responseType: 'blob' },
    );
  }

  rejectRegistration(email: string): Observable<MessageResponse> {
    return this.http.post<MessageResponse>(
      `${this.apiUrl}/registration-requests/${encodeURIComponent(email)}/reject`,
      {},
    );
  }

  update(id: string, req: UserUpdateRequest): Observable<User> {
    return this.http.put<User>(`${this.apiUrl}/${id}`, req);
  }

  delete(id: string): Observable<void> {
    return this.http.delete<void>(`${this.apiUrl}/${id}`);
  }
}