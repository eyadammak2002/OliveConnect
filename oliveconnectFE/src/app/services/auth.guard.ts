import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { catchError, map, of } from 'rxjs';
import { AuthService } from './auth.service';
import { Role } from '../models/user.model';

export const authGuard: CanActivateFn = (route) => {
  const authService = inject(AuthService);
  const router = inject(Router);

  return authService.ensureAuthenticated().pipe(
    map((user) => {
      if (!user) {
        return router.createUrlTree(['/login']);
      }
      const allowedRoles = route.data['roles'] as Role[] | undefined;
      return !allowedRoles || allowedRoles.includes(user.role)
        ? true
        : router.createUrlTree(['/login']);
    }),
    catchError(() => of(router.createUrlTree(['/login']))),
  );
};
