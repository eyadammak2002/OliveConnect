import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { catchError, map, of } from 'rxjs';
import { AuthService } from './auth.service';
import { Role } from '../models/user.model';
import { roleHomeRoute } from './role-home-route';

export const authGuard: CanActivateFn = (route) => {
  const authService = inject(AuthService);
  const router = inject(Router);

  return authService.ensureAuthenticated().pipe(
    map((user) => {
      if (!user) {
        return router.createUrlTree(['/login']);
      }
      const allowedRoles = route.data['roles'] as Role[] | undefined;
      if (!allowedRoles || allowedRoles.includes(user.role)) {
        return true;
      }
      return router.createUrlTree([roleHomeRoute(user.role)]);
    }),
    catchError(() => of(router.createUrlTree(['/login']))),
  );
};
