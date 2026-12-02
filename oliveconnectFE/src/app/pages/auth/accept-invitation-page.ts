import { LanguageSwitcher } from '../../i18n/language-switcher';
import { TranslatePipe } from '../../i18n/i18n.pipes';
import { Component, OnInit, inject, signal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { AuthService } from '../../services/auth.service';

@Component({
  selector: 'app-accept-invitation-page',
  standalone: true,
  imports: [LanguageSwitcher, TranslatePipe, ReactiveFormsModule, RouterLink],
  templateUrl: './accept-invitation-page.html',
  styleUrl: './auth-pages.css',
})
export class AcceptInvitationPage implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly route = inject(ActivatedRoute);
  private readonly authService = inject(AuthService);

  readonly token = signal('');
  readonly loading = signal(false);
  readonly success = signal<string | null>(null);
  readonly error = signal<string | null>(null);

  readonly form = this.fb.nonNullable.group({
    password: ['', [Validators.required, Validators.minLength(8)]],
    confirmPassword: ['', Validators.required],
  });

  ngOnInit(): void {
    this.token.set(this.route.snapshot.queryParamMap.get('token') ?? '');
    if (!this.token()) {
      this.error.set('auth.invite.badLink');
    }
  }

  submit(): void {
    this.form.markAllAsTouched();
    this.error.set(null);
    if (!this.token()) {
      this.error.set('auth.invite.badLink');
      return;
    }
    if (this.form.invalid) {
      return;
    }
    const { password, confirmPassword } = this.form.getRawValue();
    if (password !== confirmPassword) {
      this.error.set('auth.invite.mismatch');
      return;
    }

    this.loading.set(true);
    this.authService.acceptInvitation({ token: this.token(), password }).subscribe({
      next: ({ message }) => {
        this.loading.set(false);
        this.success.set('auth.invite.activated');
        void message;
      },
      error: (response: { error?: { error?: string } }) => {
        this.loading.set(false);
        this.error.set(response.error?.error ?? 'auth.invite.expired');
      },
    });
  }
}
