import { Routes } from '@angular/router';
import { UsersPage } from './pages/users/users-page';
import { LoginPage } from './pages/auth/login-page';
import { AcceptInvitationPage } from './pages/auth/accept-invitation-page';
import { RegistrationRequestPage } from './pages/auth/registration-request-page';
import { authGuard } from './services/auth.guard';

export const routes: Routes = [
  { path: '', redirectTo: 'login', pathMatch: 'full' },
  { path: 'login', component: LoginPage },
  { path: 'accept-invitation', component: AcceptInvitationPage },
  { path: 'registration-request', component: RegistrationRequestPage },
  { path: 'users', component: UsersPage, canActivate: [authGuard], data: { roles: ['ADMIN'] } },
  { path: '**', redirectTo: 'login' },
];