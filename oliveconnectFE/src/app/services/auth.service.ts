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

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = 'http://localhost:8080/api/auth';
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

  ensureAuthenticated(): Observable<AuthUser | null> {
    const token = this.token;
    if (!token || this.isTokenExpired(token)) {
      this.clearSession();
      return of(null);
    }
    if (this.currentUser()) {
      return of(this.currentUser());
    }
    return this.http.get<AuthUser>(`${this.apiUrl}/me`).pipe(
      tap((user) => this.userState.set(user)),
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
    localStorage.removeItem('oliveconnect.accessToken');
    this.userState.set(null);
  }

  private isTokenExpired(token: string): boolean {
    try {
      const payload = token.split('.')[1];
      if (!payload) {
        return true;
      }

      const base64Payload = payload.replace(/-/g, '+').replace(/_/g, '/');
      const paddedPayload = base64Payload.padEnd(Math.ceil(base64Payload.length / 4) * 4, '=');
      const claims = JSON.parse(atob(paddedPayload)) as { exp?: unknown };
      return typeof claims.exp !== 'number' || claims.exp * 1000 <= Date.now();
    } catch {
      return true;
    }
  }
}
