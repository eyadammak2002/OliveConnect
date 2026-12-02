import { TranslatePipe } from '../../i18n/i18n.pipes';

import { translate } from '../../i18n/i18n.service';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { Router } from '@angular/router';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { finalize } from 'rxjs';

import { TractorService } from '../../services/tractor.service';
import { AuthService } from '../../services/auth.service';
import { Tractor, TractorRequest } from '../../models/tractor.model';

type AvailabilityFilter = 'all' | 'available' | 'unavailable';

@Component({
  selector: 'app-tractors-page',
  imports: [TranslatePipe, ReactiveFormsModule],
  templateUrl: './tractors-page.html',
  styleUrl: './resources-shared.css',
})
export class TractorsPage implements OnInit {
  private fb = inject(FormBuilder);
  private tractorService = inject(TractorService);
  private authService = inject(AuthService);
  private router = inject(Router);

  readonly tractors = signal<Tractor[]>([]);
  readonly filter = signal<AvailabilityFilter>('all');
  readonly error = signal<string | null>(null);
  readonly editingId = signal<string | null>(null);
  readonly loading = signal(false);
  readonly saving = signal(false);

  readonly availableCount = computed(
    () => this.tractors().filter((t) => t.available).length
  );

  readonly unavailableCount = computed(
    () => this.tractors().length - this.availableCount()
  );

  readonly visibleTractors = computed(() => {
    const f = this.filter();
    return this.tractors().filter(
      (t) => f === 'all' || (f === 'available') === t.available
    );
  });

  readonly form = this.fb.nonNullable.group({
    reference: ['', [Validators.required, Validators.maxLength(50)]],
    brand: ['', [Validators.required, Validators.maxLength(80)]],
    model: ['', [Validators.required, Validators.maxLength(80)]],
    registrationNumber: ['', [Validators.maxLength(30)]],
    available: [true],
  });

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.error.set(null);

    this.tractorService.findAll()
      .pipe(finalize(() => this.loading.set(false)))
      .subscribe({
        next: (list) => this.tractors.set(list),
        error: (e) => this.showError(e),
      });
  }

  submit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }

    if (this.saving()) return;

    const request: TractorRequest = this.form.getRawValue();
    const id = this.editingId();

    const call = id
      ? this.tractorService.update(id, request)
      : this.tractorService.create(request);

    this.saving.set(true);
    this.error.set(null);

    call.pipe(finalize(() => this.saving.set(false))).subscribe({
      next: () => {
        this.resetForm();
        this.load();
      },
      error: (e) => this.showError(e),
    });
  }

  edit(tractor: Tractor): void {
    this.editingId.set(tractor.id);

    this.form.setValue({
      reference: tractor.reference,
      brand: tractor.brand,
      model: tractor.model,
      registrationNumber: tractor.registrationNumber ?? '',
      available: tractor.available,
    });
  }

  cancelEdit(): void {
    this.resetForm();
  }

  toggleAvailability(tractor: Tractor): void {
    this.error.set(null);

    this.tractorService.update(tractor.id, {
      reference: tractor.reference,
      brand: tractor.brand,
      model: tractor.model,
      registrationNumber: tractor.registrationNumber ?? '',
      available: !tractor.available,
    }).subscribe({
      next: () => this.load(),
      error: (e) => this.showError(e),
    });
  }

  remove(tractor: Tractor): void {
    if (!confirm(translate('res.tractors.confirmDelete', { ref: tractor.reference }))) return;

    this.error.set(null);

    this.tractorService.delete(tractor.id).subscribe({
      next: () => {
        if (this.editingId() === tractor.id) {
          this.resetForm();
        }
        this.load();
      },
      error: (e) => this.showError(e),
    });
  }

  setFilter(filter: AvailabilityFilter): void {
    this.filter.set(filter);
  }

  private resetForm(): void {
    this.editingId.set(null);
    this.form.reset({
      reference: '',
      brand: '',
      model: '',
      registrationNumber: '',
      available: true,
    });
  }

  private showError(e: unknown): void {
    const err = e as HttpErrorResponse;

    if (err.status === 401) {
      this.authService.logout();
      void this.router.navigateByUrl('/login');
      return;
    }

    if (err.status === 403) {
      this.error.set(
        'res.denied'
      );
      return;
    }

    if (err.status === 0) {
      this.error.set('res.unreachable');
      return;
    }

    const body = err.error;

    if (body && typeof body === 'object') {
      const message =
        typeof body.error === 'string'
          ? body.error
          : (Object.values(body) as string[]).join(' · ');

      this.error.set(message || 'res.genericErr');
      return;
    }

    this.error.set('res.genericErr');
  }
}
