import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { RouterLink } from '@angular/router';
import { AuthService } from '../../services/auth.service';
import { Role } from '../../models/user.model';

const landingPageByRole: Record<Role, string> = {
  ADMIN: '/users',
  FARMER: '/dashboard/farmer',
  COLLECTION_MANAGER: '/dashboard/cooperative',
  TEAM_LEADER: '/dashboard/cooperative',
  LOGISTICS_MANAGER: '/dashboard/cooperative',
  MILL_MANAGER: '/dashboard/cooperative',
};

@Component({
  selector: 'app-login-page',
  standalone: true,
  imports: [ReactiveFormsModule, RouterLink],
  templateUrl: './login-page.html',
  styleUrl: './auth-pages.css',
})
export class LoginPage {
  private readonly fb = inject(FormBuilder);
  private readonly authService = inject(AuthService);
  private readonly router = inject(Router);

  readonly loading = signal(false);
  readonly showPassword = signal(false);
  readonly error = signal<string | null>(null);

  readonly form = this.fb.nonNullable.group({
    email: ['', [Validators.required, Validators.email]],
    password: ['', Validators.required],
  });

  submit(): void {
    this.form.markAllAsTouched();
    if (this.form.invalid || this.loading()) {
      return;
    }
    this.error.set(null);
    this.loading.set(true);
    this.authService.login(this.form.getRawValue()).subscribe({
      next: ({ user }) => {
        this.loading.set(false);
        void this.router.navigateByUrl(landingPageByRole[user.role]);
      },
      error: (error: { status?: number }) => {
        this.loading.set(false);
        this.error.set(error.status === 401
          ? 'Adresse e-mail ou mot de passe incorrect, ou compte non activé.'
          : 'Connexion impossible. Réessayez dans quelques instants.');
      },
    });
  }
}
