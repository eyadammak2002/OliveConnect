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
      if (!allowedRoles || allowedRoles.includes(user.role)) {
        return true;
      }
      if (user.role === 'LOGISTICS_MANAGER') {
        return router.createUrlTree(['/resources/workers']);
      }
      if (user.role === 'FARMER') {
        return router.createUrlTree(['/dashboard/farmer']);
      }
      if (user.role === 'ADMIN') {
        return router.createUrlTree(['/users']);
      }
      if (user.role === 'TEAM_LEADER') {
        return router.createUrlTree(['/team-leader/overview']);
      }
      if (['COLLECTION_MANAGER', 'MILL_MANAGER'].includes(user.role)) {
        return router.createUrlTree(['/orchard-map']);
      }
      return router.createUrlTree(['/login']);
    }),
    catchError(() => of(router.createUrlTree(['/login']))),
  );
};
