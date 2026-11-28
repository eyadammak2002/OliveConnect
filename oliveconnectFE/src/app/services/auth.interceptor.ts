import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, throwError } from 'rxjs';
import { AuthService } from './auth.service';

const publicAuthEndpoints = [
  '/api/auth/login',
  '/api/auth/accept-invitation',
  '/api/auth/registration-requests',
];

export const authInterceptor: HttpInterceptorFn = (request, next) => {
  const authService = inject(AuthService);
  const router = inject(Router);
  const isPublicAuthRequest = publicAuthEndpoints.some((endpoint) => request.url.endsWith(endpoint));
  const isLoginRequest = request.url.split('?')[0].replace(/\/$/, '').endsWith('/api/auth/login');
  const token = sessionStorage.getItem('oliveconnect.accessToken');

  if (!token || isPublicAuthRequest) {
    return next(request).pipe(
      catchError((error: unknown) => {
        if (error instanceof HttpErrorResponse && error.status === 401 && !isLoginRequest) {
          authService.logout();
          void router.navigate(['/login']);
        }
        return throwError(() => error);
      }),
    );
  }

  return next(request.clone({
    setHeaders: { Authorization: `Bearer ${token}` },
  })).pipe(
    catchError((error: unknown) => {
      if (error instanceof HttpErrorResponse && error.status === 401 && !isLoginRequest) {
        authService.logout();
        void router.navigate(['/login']);
      }
      return throwError(() => error);
    }),
  );
};
