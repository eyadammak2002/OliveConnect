import { HttpInterceptorFn } from '@angular/common/http';

const publicAuthEndpoints = [
  '/api/auth/login',
  '/api/auth/accept-invitation',
  '/api/auth/registration-requests',
];

export const authInterceptor: HttpInterceptorFn = (request, next) => {
  const isPublicAuthRequest = publicAuthEndpoints.some((endpoint) => request.url.endsWith(endpoint));
  const token = sessionStorage.getItem('oliveconnect.accessToken');

  if (!token || isPublicAuthRequest) {
    return next(request);
  }

  return next(request.clone({
    setHeaders: { Authorization: `Bearer ${token}` },
  }));
};
