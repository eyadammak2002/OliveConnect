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
  const isLoginRequest = request.url.endsWith('/api/auth/login');
  const token = authService.token;

  const outgoing = !token || isPublicAuthRequest
    ? request
    : request.clone({ setHeaders: { Authorization: `Bearer ${token}` } });

  return next(outgoing).pipe(
    catchError((error: unknown) => {
      if (error instanceof HttpErrorResponse && error.status === 401 && !isLoginRequest) {
        authService.logout();
        if (!router.url.startsWith('/login')) {
          router.navigate(['/login']);
        }
      }
      return throwError(() => error);
    }),
  );
};
