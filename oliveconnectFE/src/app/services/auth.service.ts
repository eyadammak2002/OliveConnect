import { API_BASE_URL } from '../api.config';
import { Injectable, inject, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable, catchError, of, tap, throwError } from 'rxjs';
import {
  AcceptInvitationRequest,
  AuthResponse,
  AuthUser,
  LoginRequest,
  MessageResponse,
  RegistrationRequestSubmission,
} from '../models/auth.model';
import { I18nService } from '../i18n/i18n.service';

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
<<<<<<< HEAD
  private readonly i18n = inject(I18nService);
  private readonly apiUrl = 'http://localhost:8080/api/auth';
=======
  private readonly apiUrl = `${API_BASE_URL}/api/auth`;
>>>>>>> origin
  private readonly userState = signal<AuthUser | null>(null);

  readonly currentUser = this.userState.asReadonly();

  get token(): string | null {
    return sessionStorage.getItem('oliveconnect.accessToken');
  }

  login(request: LoginRequest): Observable<AuthResponse> {
    return this.http.post<AuthResponse>(`${this.apiUrl}/login`, request).pipe(
      tap((response) => {
        sessionStorage.setItem('oliveconnect.accessToken', response.token);
        this.userState.set(response.user);
        this.i18n.syncWithAccount(response.user.language);
      }),
    );
  }

  acceptInvitation(request: AcceptInvitationRequest): Observable<MessageResponse> {
    return this.http.post<MessageResponse>(`${this.apiUrl}/accept-invitation`, request);
  }

  requestRegistration(request: RegistrationRequestSubmission, supportingDocument: File): Observable<MessageResponse> {
    const body = new FormData();
    body.append('request', new Blob([JSON.stringify(request)], { type: 'application/json' }));
    body.append('supportingDocument', supportingDocument);
    return this.http.post<MessageResponse>(`${this.apiUrl}/registration-requests`, body);
  }

  isTokenExpired(token: string | null = this.token): boolean {
    if (!token) {
      return true;
    }
    try {
      const payload = token.split('.')[1];
      const json = atob(payload.replace(/-/g, '+').replace(/_/g, '/'));
      const exp = JSON.parse(json)?.exp;
      return typeof exp !== 'number' || exp * 1000 <= Date.now();
    } catch {
      return true;
    }
  }

  ensureAuthenticated(): Observable<AuthUser | null> {
    if (!this.token || this.isTokenExpired()) {
      this.clearSession();
      return of(null);
    }
    if (this.currentUser()) {
      return of(this.currentUser());
    }
    return this.http.get<AuthUser>(`${this.apiUrl}/me`).pipe(
      tap((user) => { this.userState.set(user); this.i18n.syncWithAccount(user.language); }),
      catchError((error: unknown) => {
        this.clearSession();
        return throwError(() => error);
      }),
    );
  }

  logout(): void {
    this.clearSession();
  }

  private clearSession(): void {
    sessionStorage.removeItem('oliveconnect.accessToken');
    this.userState.set(null);
  }
}
