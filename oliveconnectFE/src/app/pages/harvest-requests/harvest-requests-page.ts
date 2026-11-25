import { Component, OnInit, inject, signal } from '@angular/core';
import { DatePipe, DecimalPipe } from '@angular/common';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { finalize } from 'rxjs';
import { HarvestRequestService } from '../../services/harvest-request.service';
import { OrchardService } from '../../services/orchard.service';
import { HarvestRequest, HarvestRequestStatus, HarvestRequestType } from '../../models/harvest-request.model';
import { Orchard } from '../../models/orchard.model';

@Component({
  selector: 'app-harvest-requests-page',
  imports: [ReactiveFormsModule, DatePipe, DecimalPipe],
  templateUrl: './harvest-requests-page.html',
  styleUrl: './harvest-requests-page.css',
})
export class HarvestRequestsPage implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly service = inject(HarvestRequestService);
  private readonly orchardService = inject(OrchardService);

  readonly requests = signal<HarvestRequest[]>([]);
  readonly orchards = signal<Orchard[]>([]);
  readonly loading = signal(true);
  readonly saving = signal(false);
  readonly editingId = signal<string | null>(null);
  readonly error = signal<string | null>(null);
  readonly success = signal<string | null>(null);

  readonly form = this.fb.nonNullable.group({
    orchardId: ['', Validators.required],
    requestType: ['PLANNED' as HarvestRequestType, Validators.required],
    preferredDate: [''],
    estimatedQuantityKg: [100, [Validators.required, Validators.min(1), Validators.max(1000000)]],
    notes: ['', Validators.maxLength(1000)],
  });

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.service.findMine()
      .pipe(finalize(() => this.loading.set(false)))
      .subscribe({
        next: (requests) => this.requests.set(requests),
        error: (error) => this.showError(error),
      });
    this.orchardService.findMine().subscribe({
      next: (orchards) => this.orchards.set(orchards),
      error: (error) => this.showError(error),
    });
  }

  submit(): void {
    this.form.markAllAsTouched();
    if (this.form.invalid || this.saving()) return;
    this.saving.set(true);
    this.error.set(null);
    this.success.set(null);
    const raw = this.form.getRawValue();
    const request = {
      orchardId: raw.orchardId,
      requestType: raw.requestType,
      preferredDate: raw.requestType === 'PLANNED' && raw.preferredDate ? raw.preferredDate : null,
      estimatedQuantityKg: Number(raw.estimatedQuantityKg),
      notes: raw.notes.trim() || null,
    };
    const id = this.editingId();
    const operation = id ? this.service.update(id, request) : this.service.create(request);
    operation.pipe(finalize(() => this.saving.set(false))).subscribe({
      next: () => {
        this.success.set(id
          ? 'La demande de récolte a été mise à jour.'
          : 'Votre demande de récolte a été envoyée au responsable de collecte.');
        this.cancelEdit();
        this.load();
      },
      error: (error) => this.showError(error),
    });
  }

  edit(request: HarvestRequest): void {
    if (request.status !== 'PENDING') return;
    this.editingId.set(request.id);
    this.error.set(null);
    this.success.set(null);
    this.form.reset({
      orchardId: request.orchardId,
      requestType: request.requestType,
      preferredDate: request.preferredDate ?? '',
      estimatedQuantityKg: request.estimatedQuantityKg,
      notes: request.notes ?? '',
    });
  }

  cancelEdit(): void {
    this.editingId.set(null);
    this.form.reset({
      orchardId: '',
      requestType: 'PLANNED',
      preferredDate: '',
      estimatedQuantityKg: 100,
      notes: '',
    });
  }

  cancelRequest(request: HarvestRequest): void {
    if (request.status !== 'PENDING') return;
    if (!confirm(`Annuler la demande de récolte pour « ${request.orchardName} » ?`)) return;
    this.service.cancel(request.id).subscribe({
      next: () => {
        this.success.set('La demande de récolte a été annulée.');
        this.load();
      },
      error: (error) => this.showError(error),
    });
  }

  typeLabel(type: HarvestRequestType): string {
    return type === 'URGENT' ? 'Récolte urgente' : 'Récolte planifiée';
  }

  statusLabel(status: HarvestRequestStatus): string {
    return {
      PENDING: 'En attente',
      APPROVED: 'Approuvée',
      SCHEDULED: 'Planifiée',
      CANCELLED: 'Annulée',
      COMPLETED: 'Terminée',
    }[status];
  }

  canEdit(request: HarvestRequest): boolean {
    return request.status === 'PENDING';
  }

  private showError(error: { status?: number; error?: { error?: string } }): void {
    if (error.status === 0) {
      this.error.set('Backend injoignable sur le port 8080.');
    } else {
      this.error.set(error.error?.error ?? 'Impossible de traiter la demande de récolte.');
    }
  }
}
