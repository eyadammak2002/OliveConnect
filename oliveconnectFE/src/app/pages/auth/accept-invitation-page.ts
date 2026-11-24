import { Component, OnInit, inject, signal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { AuthService } from '../../services/auth.service';

@Component({
  selector: 'app-accept-invitation-page',
  standalone: true,
  imports: [ReactiveFormsModule, RouterLink],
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
      this.error.set('Le lien d’invitation est incomplet ou invalide.');
    }
  }

  submit(): void {
    this.form.markAllAsTouched();
    this.error.set(null);
    if (!this.token()) {
      this.error.set('Le lien d’invitation est incomplet ou invalide.');
      return;
    }
    if (this.form.invalid) {
      return;
    }
    const { password, confirmPassword } = this.form.getRawValue();
    if (password !== confirmPassword) {
      this.error.set('Les deux mots de passe ne correspondent pas.');
      return;
    }

    this.loading.set(true);
    this.authService.acceptInvitation({ token: this.token(), password }).subscribe({
      next: ({ message }) => {
        this.loading.set(false);
        this.success.set(message);
      },
      error: (response: { error?: { error?: string } }) => {
        this.loading.set(false);
        this.error.set(response.error?.error ?? 'Invitation invalide ou expirée. Demandez une nouvelle invitation à un administrateur.');
      },
    });
  }
}
