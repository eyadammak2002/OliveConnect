import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, throwError } from 'rxjs';
import { AuthService } from './auth.service';
import { lang } from '../i18n/i18n.service';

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

  // Langue de l'interface : les textes calculés par le serveur (indicateurs, recommandations, erreurs) la suivent.
  const headers: Record<string, string> = { 'Accept-Language': lang() };
  if (token && !isPublicAuthRequest) headers['Authorization'] = `Bearer ${token}`;
  const outgoing = request.clone({ setHeaders: headers });

  return next(outgoing).pipe(
    catchError((error: unknown) => {
      if (error instanceof HttpErrorResponse && error.status === 401 && !isLoginRequest) {
        authService.logout();
        if (!router.url.startsWith('/login')) {
          // Promesse volontairement ignorée : la redirection ne doit pas bloquer la propagation de l'erreur 401.
          void router.navigate(['/login']);
        }
      }
      return throwError(() => error);
    }),
  );
};
