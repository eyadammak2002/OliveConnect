import { LanguageSwitcher } from '../../i18n/language-switcher';
import { TranslatePipe } from '../../i18n/i18n.pipes';
import { Component, inject, signal } from '@angular/core';
import { ElementRef, ViewChild } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { AuthService } from '../../services/auth.service';

@Component({
  selector: 'app-registration-request-page',
  standalone: true,
  imports: [LanguageSwitcher, TranslatePipe, ReactiveFormsModule, RouterLink],
  templateUrl: './registration-request-page.html',
  styleUrls: ['./auth-light.css', './registration-request-page.css'],
})
export class RegistrationRequestPage {
  private readonly fb = inject(FormBuilder);
  private readonly authService = inject(AuthService);

  readonly loading = signal(false);
  readonly success = signal<string | null>(null);
  readonly error = signal<string | null>(null);
  readonly supportingDocument = signal<File | null>(null);
  readonly documentDragActive = signal(false);

  readonly form = this.fb.nonNullable.group({
    firstName: ['', [Validators.required, Validators.maxLength(80)]],
    lastName: ['', [Validators.required, Validators.maxLength(80)]],
    email: ['', [Validators.required, Validators.email]],
    phone: ['', [Validators.required, Validators.pattern(/^[+0-9][0-9 ()-]{6,19}$/)]],
    agriculturalStatus: ['OWNER' as 'OWNER' | 'OPERATOR', Validators.required],
    farmName: ['', [Validators.required, Validators.maxLength(150)]],
    governorate: ['', [Validators.required, Validators.maxLength(100)]],
    delegation: ['', [Validators.required, Validators.maxLength(100)]],
    farmAddress: ['', [Validators.required, Validators.maxLength(250)]],
    totalAreaHectares: [0, [Validators.required, Validators.min(0.01)]],
    orchardCount: [1, [Validators.required, Validators.min(1)]],
    oliveVarieties: ['', [Validators.required, Validators.maxLength(500)]],
    oliveTreeCount: [1, [Validators.required, Validators.min(1)]],
  });

  @ViewChild('supportingDocumentInput') private supportingDocumentInput?: ElementRef<HTMLInputElement>;

  setSupportingDocument(event: Event): void {
    const input = event.target as HTMLInputElement;
    this.selectSupportingDocument(input.files?.[0] ?? null);
  }

  onDocumentDragOver(event: DragEvent): void {
    event.preventDefault();
    this.documentDragActive.set(true);
  }

  onDocumentDragLeave(event: DragEvent): void {
    event.preventDefault();
    this.documentDragActive.set(false);
  }

  onDocumentDrop(event: DragEvent): void {
    event.preventDefault();
    this.documentDragActive.set(false);
    const file = event.dataTransfer?.files[0];
    if (file) this.selectSupportingDocument(file);
  }

  private selectSupportingDocument(file: File | null): void {
    if (file && !/\.(pdf|jpe?g|png)$/i.test(file.name)) {
      this.supportingDocument.set(null);
      this.error.set('auth.reg.errFormat');
      if (this.supportingDocumentInput) {
        this.supportingDocumentInput.nativeElement.value = '';
      }
      return;
    }
    this.supportingDocument.set(file);
    this.error.set(null);
  }

  submit(): void {
    this.form.markAllAsTouched();
    if (this.form.invalid || this.loading()) {
      return;
    }
    const document = this.supportingDocument();
    if (!document) {
      this.error.set('auth.reg.errMissing');
      return;
    }
    if (document.size > 5 * 1024 * 1024) {
      this.error.set('auth.reg.errSize');
      return;
    }

    this.error.set(null);
    this.success.set(null);
    this.loading.set(true);
    this.authService.requestRegistration(this.form.getRawValue(), document).subscribe({
      next: ({ message }) => {
        this.loading.set(false);
        this.success.set('auth.reg.sent');
        void message;
        this.form.reset();
        this.supportingDocument.set(null);
        if (this.supportingDocumentInput) {
          this.supportingDocumentInput.nativeElement.value = '';
        }
      },
      error: (response: { status?: number; error?: { error?: string } }) => {
        this.loading.set(false);
        this.error.set(response.error?.error ?? (
          response.status === 409
            ? 'auth.reg.errExists'
            : 'auth.reg.errSend'
        ));
      },
    });
  }
}
