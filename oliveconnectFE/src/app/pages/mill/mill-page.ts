import { TranslatePipe, LocaleNumberPipe, LocaleDatePipe } from '../../i18n/i18n.pipes';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { enumLabel, translate } from '../../i18n/i18n.service';
import { HttpErrorResponse } from '@angular/common/http';
import { Router } from '@angular/router';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { finalize, forkJoin } from 'rxjs';
import { MillService } from '../../services/mill.service';
import { ReceiptService } from '../../services/receipt.service';
import { AuthService } from '../../services/auth.service';
import {
  Mill,
  MillDaySummary,
  MillRequest,
  ReceivableBenne,
  ReceivableTour,
  Receipt,
  ReceiptQuality,
  ReceiptRequest,
} from '../../models/mill.model';

function todayIso(): string {
  return new Date().toLocaleDateString('en-CA'); // AAAA-MM-JJ
}

@Component({
  selector: 'app-mill-page',
  imports: [TranslatePipe, LocaleNumberPipe, LocaleDatePipe, ReactiveFormsModule],
  templateUrl: './mill-page.html',
  styleUrls: ['../resources/resources-shared.css', './mill-page.css'],
})
export class MillPage implements OnInit {
  private fb = inject(FormBuilder);
  private millService = inject(MillService);
  private receiptService = inject(ReceiptService);
  private authService = inject(AuthService);
  private router = inject(Router);

  readonly qualities: { value: ReceiptQuality; label: string }[] = [
    { value: 'EXCELLENT', get label() { return enumLabel('receiptQuality', 'EXCELLENT'); } },
    { value: 'GOOD', get label() { return enumLabel('receiptQuality', 'GOOD'); } },
    { value: 'AVERAGE', get label() { return enumLabel('receiptQuality', 'AVERAGE'); } },
    { value: 'POOR', get label() { return enumLabel('receiptQuality', 'POOR'); } },
  ];

  readonly mills = signal<Mill[]>([]);
  readonly selectedMillId = signal<string | null>(null);
  readonly summary = signal<MillDaySummary | null>(null);
  readonly receipts = signal<Receipt[]>([]);
  readonly tours = signal<ReceivableTour[]>([]);
  readonly selectedTourId = signal('');
  readonly day = signal(todayIso());
  readonly error = signal<string | null>(null);
  readonly loading = signal(false);
  readonly saving = signal(false);
  readonly millFormOpen = signal(false);
  readonly editingMill = signal(false);

  readonly role = computed(() => String(this.authService.currentUser()?.role ?? ''));
  readonly isOperator = computed(() => this.role() === 'MILL_MANAGER');
  readonly canManageMill = computed(() => this.role() === 'MILL_MANAGER' || this.role() === 'ADMIN');

  readonly selectedMill = computed(() => this.mills().find((m) => m.id === this.selectedMillId()) ?? null);
  readonly selectedTour = computed(() => this.tours().find((t) => t.tourId === this.selectedTourId()) ?? null);
  readonly capacityRate = computed(() => {
    const mill = this.selectedMill();
    if (!mill || mill.dailyCapacityKg <= 0) return 0;
    return Math.min(100, Math.max(0, (mill.availableCapacityKg / mill.dailyCapacityKg) * 100));
  });

  readonly millForm = this.fb.nonNullable.group({
    name: ['', [Validators.required, Validators.maxLength(120)]],
    location: ['', [Validators.required, Validators.maxLength(200)]],
    dailyCapacityKg: [0, [Validators.required, Validators.min(0)]],
    active: [true],
  });

  readonly capacityForm = this.fb.nonNullable.group({
    availableCapacityKg: [0, [Validators.required, Validators.min(0)]],
  });

  readonly receptionForm = this.fb.nonNullable.group({
    tourId: [''],
    benneReference: ['', [Validators.required, Validators.maxLength(60)]],
    weightKg: [0, [Validators.required, Validators.min(0.1)]],
    quality: ['GOOD' as ReceiptQuality, Validators.required],
    acidityPercent: [null as number | null, [Validators.min(0), Validators.max(100)]],
    notes: ['', Validators.maxLength(500)],
  });

  ngOnInit(): void {
    this.loadMills();
    if (this.isOperator()) this.loadTours();
  }

  statusLabel(status: string): string {
    return enumLabel('tourStatus', status, status);
  }

  qualityLabel(quality: ReceiptQuality): string {
    return this.qualities.find((q) => q.value === quality)?.label ?? quality;
  }

  qualityWeight(quality: ReceiptQuality): number {
    return this.summary()?.weightByQuality?.[quality] ?? 0;
  }

  qualityShare(quality: ReceiptQuality): number {
    const total = this.summary()?.totalWeightKg ?? 0;
    return total > 0 ? (this.qualityWeight(quality) / total) * 100 : 0;
  }

  /* ---------- chargement ---------- */

  loadMills(preferId?: string): void {
    this.loading.set(true);
    this.millService.findAll()
      .pipe(finalize(() => this.loading.set(false)))
      .subscribe({
        next: (list) => {
          this.mills.set(list);
          const wanted = preferId ?? this.selectedMillId();
          const chosen = list.find((m) => m.id === wanted) ?? list.find((m) => m.active) ?? list[0] ?? null;
          this.selectedMillId.set(chosen?.id ?? null);
          this.syncCapacityForm();
          if (chosen) {
            this.loadDay();
          } else {
            this.summary.set(null);
            this.receipts.set([]);
            if (this.canManageMill()) this.openMillForm(false);
          }
        },
        error: (e) => this.showError(e),
      });
  }

  loadTours(): void {
    this.receiptService.findReceivableTours().subscribe({
      next: (list) => this.tours.set(list),
      error: (e) => this.showError(e),
    });
  }

  loadDay(): void {
    const id = this.selectedMillId();
    if (!id) return;
    forkJoin({
      summary: this.millService.summary(id, this.day()),
      receipts: this.receiptService.findByMillAndDay(id, this.day()),
    }).subscribe({
      next: ({ summary, receipts }) => {
        this.summary.set(summary);
        this.receipts.set(receipts);
      },
      error: (e) => this.showError(e),
    });
  }

  selectMill(event: Event): void {
    this.selectedMillId.set((event.target as HTMLSelectElement).value || null);
    this.syncCapacityForm();
    this.loadDay();
  }

  onDayChange(event: Event): void {
    const value = (event.target as HTMLInputElement).value;
    if (!value) return;
    this.day.set(value);
    this.loadDay();
  }

  onTourChange(event: Event): void {
    this.selectedTourId.set((event.target as HTMLSelectElement).value);
  }

  pickBenne(benne: ReceivableBenne): void {
    this.receptionForm.controls.benneReference.setValue(benne.reference);
  }

  /* ---------- capacité ---------- */

  submitCapacity(): void {
    const id = this.selectedMillId();
    if (!id) return;
    if (this.capacityForm.invalid) {
      this.capacityForm.markAllAsTouched();
      return;
    }
    if (this.saving()) return;

    this.saving.set(true);
    this.error.set(null);
    this.millService.updateCapacity(id, this.capacityForm.getRawValue().availableCapacityKg)
      .pipe(finalize(() => this.saving.set(false)))
      .subscribe({
        next: () => this.loadMills(id),
        error: (e) => this.showError(e),
      });
  }

  private syncCapacityForm(): void {
    const mill = this.selectedMill();
    this.capacityForm.reset({ availableCapacityKg: mill?.availableCapacityKg ?? 0 });
  }

  /* ---------- réception ---------- */

  submitReception(): void {
    const millId = this.selectedMillId();
    if (!millId) return;
    if (this.receptionForm.invalid) {
      this.receptionForm.markAllAsTouched();
      return;
    }
    if (this.saving()) return;

    const v = this.receptionForm.getRawValue();
    const request: ReceiptRequest = {
      millId,
      tourId: v.tourId || null,
      benneReference: v.benneReference.trim(),
      weightKg: Number(v.weightKg),
      quality: v.quality,
      acidityPercent: v.acidityPercent ?? null,
      notes: v.notes.trim() || null,
    };

    this.saving.set(true);
    this.error.set(null);
    this.receiptService.register(request)
      .pipe(finalize(() => this.saving.set(false)))
      .subscribe({
        next: () => {
          this.receptionForm.reset({ tourId: v.tourId, benneReference: '', weightKg: 0, quality: 'GOOD', acidityPercent: null, notes: '' });
          this.day.set(todayIso());
          this.loadMills(millId);
          this.loadTours();
        },
        error: (e) => this.showError(e),
      });
  }

  /* ---------- fiche du pressoir ---------- */

  openMillForm(edit: boolean): void {
    const mill = this.selectedMill();
    this.editingMill.set(edit && !!mill);
    if (edit && mill) {
      this.millForm.setValue({
        name: mill.name,
        location: mill.location,
        dailyCapacityKg: mill.dailyCapacityKg,
        active: mill.active,
      });
    } else {
      this.millForm.reset({ name: '', location: '', dailyCapacityKg: 0, active: true });
    }
    this.millFormOpen.set(true);
  }

  cancelMillForm(): void {
    this.millFormOpen.set(false);
  }

  submitMill(): void {
    if (this.millForm.invalid) {
      this.millForm.markAllAsTouched();
      return;
    }
    if (this.saving()) return;

    const request: MillRequest = this.millForm.getRawValue();
    const id = this.selectedMillId();
    const editing = this.editingMill() && !!id;
    const call = editing ? this.millService.update(id as string, request) : this.millService.create(request);

    this.saving.set(true);
    this.error.set(null);
    call.pipe(finalize(() => this.saving.set(false))).subscribe({
      next: (mill) => {
        this.millFormOpen.set(false);
        this.loadMills(mill.id);
      },
      error: (e) => this.showError(e),
    });
  }

  /* ---------- erreurs ---------- */

  private showError(e: unknown): void {
    const err = e as HttpErrorResponse;
    if (err.status === 401) {
      // Le JWT expire après 15 minutes : retour à la connexion.
      this.authService.logout();
      void this.router.navigateByUrl('/login');
      return;
    }
    if (err.status === 403) {
      this.error.set('mill.errForbidden');
      return;
    }
    if (err.status === 0) {
      this.error.set('common.errors.unreachable');
      return;
    }
    const body = err.error;
    if (body && typeof body === 'object') {
      const message = typeof body.error === 'string' ? body.error : (Object.values(body) as string[]).join(' · ');
      this.error.set(message || 'common.errors.generic');
      return;
    }
    this.error.set('common.errors.generic');
  }
}