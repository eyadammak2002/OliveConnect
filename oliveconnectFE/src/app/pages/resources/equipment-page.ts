import { TranslatePipe, LocaleNumberPipe, LocaleDatePipe } from '../../i18n/i18n.pipes';
import { enumLabel, translate } from '../../i18n/i18n.service';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { Router } from '@angular/router';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { finalize } from 'rxjs';
import { EquipmentService } from '../../services/equipment.service';
import { AuthService } from '../../services/auth.service';
import { Equipment, EquipmentRequest, EquipmentType } from '../../models/equipment.model';

type TypeFilter = 'all' | EquipmentType;

@Component({
  selector: 'app-equipment-page',
  imports: [TranslatePipe, LocaleNumberPipe, LocaleDatePipe, ReactiveFormsModule],
  templateUrl: './equipment-page.html',
  styleUrls: ['./resources-shared.css', './equipment-page.css'],
})
export class EquipmentPage implements OnInit {
  private fb = inject(FormBuilder);
  private equipmentService = inject(EquipmentService);
  private authService = inject(AuthService);
  private router = inject(Router);

  readonly types: { value: EquipmentType; label: string }[] = [
    { value: 'NET', get label() { return enumLabel('equipmentType', 'NET'); } },
    { value: 'SHAKER', get label() { return enumLabel('equipmentType', 'SHAKER'); } },
  ];

  readonly items = signal<Equipment[]>([]);
  readonly typeFilter = signal<TypeFilter>('all');
  readonly lowOnly = signal(false);
  readonly error = signal<string | null>(null);
  readonly editingId = signal<string | null>(null);
  readonly restockTarget = signal<Equipment | null>(null);
  readonly loading = signal(false);
  readonly saving = signal(false);

  readonly totalUnits = computed(() => this.items().reduce((sum, e) => sum + e.quantity, 0));
  readonly lowCount = computed(() => this.items().filter((e) => e.lowStock).length);
  readonly visibleItems = computed(() => {
    const type = this.typeFilter();
    const low = this.lowOnly();
    return this.items().filter((e) => (type === 'all' || e.type === type) && (!low || e.lowStock));
  });

  readonly form = this.fb.nonNullable.group({
    type: ['NET' as EquipmentType, Validators.required],
    reference: ['', [Validators.required, Validators.maxLength(60)]],
    quantity: [0, [Validators.required, Validators.min(0), Validators.pattern(/^\d+$/)]],
    lowStockThreshold: [0, [Validators.required, Validators.min(0), Validators.pattern(/^\d+$/)]],
  });

  readonly restockForm = this.fb.nonNullable.group({
    quantity: [1, [Validators.required, Validators.min(1), Validators.max(100000), Validators.pattern(/^\d+$/)]],
  });

  ngOnInit(): void {
    this.load();
  }

  typeLabel(type: EquipmentType): string {
    return this.types.find((t) => t.value === type)?.label ?? type;
  }

  load(): void {
    this.loading.set(true);
    this.equipmentService.findAll()
      .pipe(finalize(() => this.loading.set(false)))
      .subscribe({
        next: (list) => this.items.set(list),
        error: (e) => this.showError(e),
      });
  }

  submit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    if (this.saving()) return;

    const request: EquipmentRequest = this.form.getRawValue();
    const id = this.editingId();
    const call = id ? this.equipmentService.update(id, request) : this.equipmentService.create(request);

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

  edit(item: Equipment): void {
    this.restockTarget.set(null);
    this.editingId.set(item.id);
    this.form.setValue({
      type: item.type,
      reference: item.reference,
      quantity: item.quantity,
      lowStockThreshold: item.lowStockThreshold,
    });
  }

  cancelEdit(): void {
    this.resetForm();
  }

  openRestock(item: Equipment): void {
    this.resetForm();
    this.error.set(null);
    this.restockForm.reset({ quantity: 1 });
    this.restockTarget.set(item);
  }

  cancelRestock(): void {
    this.restockTarget.set(null);
  }

  submitRestock(): void {
    const target = this.restockTarget();
    if (!target) return;
    if (this.restockForm.invalid) {
      this.restockForm.markAllAsTouched();
      return;
    }
    if (this.saving()) return;

    this.saving.set(true);
    this.error.set(null);
    this.equipmentService.restock(target.id, this.restockForm.getRawValue())
      .pipe(finalize(() => this.saving.set(false)))
      .subscribe({
        next: () => {
          this.restockTarget.set(null);
          this.load();
        },
        error: (e) => this.showError(e),
      });
  }

  remove(item: Equipment): void {
    if (!confirm(translate('res.equipment.confirmDelete', { ref: item.reference }))) return;
    this.error.set(null);
    this.equipmentService.delete(item.id).subscribe({
      next: () => {
        if (this.editingId() === item.id) this.resetForm();
        if (this.restockTarget()?.id === item.id) this.restockTarget.set(null);
        this.load();
      },
      error: (e) => this.showError(e),
    });
  }

  setTypeFilter(filter: TypeFilter): void {
    this.typeFilter.set(filter);
  }

  toggleLowOnly(): void {
    this.lowOnly.update((v) => !v);
  }

  private resetForm(): void {
    this.editingId.set(null);
    this.form.reset({ type: 'NET', reference: '', quantity: 0, lowStockThreshold: 0 });
  }

  private showError(e: unknown): void {
    const err = e as HttpErrorResponse;
    if (err.status === 401) {
      // Le JWT expire après 15 minutes : retour à la connexion.
      this.authService.logout();
      void this.router.navigateByUrl('/login');
      return;
    }
    if (err.status === 403) {
      this.error.set('res.denied');
      return;
    }
    if (err.status === 0) {
      this.error.set('res.unreachable');
      return;
    }
    const body = err.error;
    if (body && typeof body === 'object') {
      const message = typeof body.error === 'string' ? body.error : (Object.values(body) as string[]).join(' · ');
      this.error.set(message || 'res.genericErr');
      return;
    }
    this.error.set('res.genericErr');
  }
}
