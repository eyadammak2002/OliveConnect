import { Component, computed, inject, signal } from '@angular/core';
import { DatePipe, DecimalPipe, PercentPipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { HttpErrorResponse } from '@angular/common/http';
import { finalize } from 'rxjs';
import { MillService } from '../../services/mill.service';
import { AuthService } from '../../services/auth.service';
import { PressoirOverview, PressoirTour, ReceiptQuality } from '../../models/mill.model';

interface ReceptionDraft {
  pressoir: PressoirOverview;
  tour: PressoirTour;
  weightKg: number | null;
  quality: ReceiptQuality;
  acidityPercent: number | null;
  notes: string;
  availableCapacityKg: number | null;
}

/** Liste des pressoirs : une carte par pressoir, avec le tableau des tournées qui lui sont affectées. */
@Component({
  selector: 'app-pressoirs-page',
  imports: [DatePipe, DecimalPipe, PercentPipe, FormsModule],
  templateUrl: './pressoirs-page.html',
  styleUrl: './pressoirs-page.css',
})
export class PressoirsPage {
  private readonly api = inject(MillService);
  private readonly auth = inject(AuthService);

  readonly pressoirs = signal<PressoirOverview[]>([]);
  readonly loading = signal(true);
  readonly saving = signal(false);
  readonly error = signal<string | null>(null);
  readonly success = signal<string | null>(null);
  readonly draft = signal<ReceptionDraft | null>(null);
  readonly modalError = signal<string | null>(null);
  /** Seul le responsable du pressoir enregistre les réceptions (règle du backend). */
  readonly canReceive = computed(() => this.auth.currentUser()?.role === 'MILL_MANAGER');

  readonly qualities: { value: ReceiptQuality; label: string }[] = [
    { value: 'EXCELLENT', label: 'Excellente — extra vierge' },
    { value: 'GOOD', label: 'Bonne — vierge' },
    { value: 'AVERAGE', label: 'Moyenne — courante' },
    { value: 'POOR', label: 'Faible — lampante' },
  ];

  constructor() {
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.api.overview().pipe(finalize(() => this.loading.set(false))).subscribe({
      next: (list) => { this.pressoirs.set(list); this.error.set(null); },
      error: (e) => this.error.set(this.message(e, 'Impossible de charger la liste des pressoirs.')),
    });
  }

  statusLabel(t: PressoirTour): string {
    if (t.received) return 'Réceptionnée';
    return { PLANNED: 'Planifiée', IN_PROGRESS: 'En route', COMPLETED: 'Arrivée', CANCELLED: 'Annulée' }[t.status];
  }

  /** La réception est possible pour une tournée en cours (en route) ou terminée, pas encore réceptionnée. */
  canReceiveTour(t: PressoirTour): boolean {
    return this.canReceive() && !t.received && (t.status === 'IN_PROGRESS' || t.status === 'COMPLETED');
  }

  capacityRate(p: PressoirOverview): number {
    return p.dailyCapacityKg > 0 ? Math.round((p.availableCapacityKg / p.dailyCapacityKg) * 100) : 0;
  }

  openReception(pressoir: PressoirOverview, tour: PressoirTour): void {
    const weight = tour.harvestedKg ?? (tour.estimatedKg || null);
    this.modalError.set(null);
    this.draft.set({
      pressoir, tour, weightKg: weight, quality: 'GOOD', acidityPercent: null, notes: '',
      availableCapacityKg: weight !== null ? Math.max(0, Math.round(pressoir.availableCapacityKg - weight)) : pressoir.availableCapacityKg,
    });
  }

  closeReception(): void {
    if (!this.saving()) this.draft.set(null);
  }

  /** Recalcule la capacité restante proposée quand le poids pesé change. */
  onWeightChange(weight: number | null): void {
    const d = this.draft();
    if (!d) return;
    this.draft.set({
      ...d, weightKg: weight,
      availableCapacityKg: weight !== null && weight > 0 ? Math.max(0, Math.round(d.pressoir.availableCapacityKg - weight)) : d.availableCapacityKg,
    });
  }

  patch(p: Partial<ReceptionDraft>): void {
    const d = this.draft();
    if (d) this.draft.set({ ...d, ...p });
  }

  submitReception(): void {
    const d = this.draft();
    if (!d) return;
    if (!d.weightKg || d.weightKg <= 0) return this.modalError.set('Saisissez le poids réellement pesé (kg).');
    if (d.acidityPercent !== null && (d.acidityPercent < 0 || d.acidityPercent > 100)) return this.modalError.set('L’acidité doit être comprise entre 0 et 100 %.');
    if (d.availableCapacityKg !== null && d.availableCapacityKg < 0) return this.modalError.set('La capacité disponible ne peut pas être négative.');
    this.saving.set(true);
    this.modalError.set(null);
    this.api.receiveTour(d.tour.tourId, {
      weightKg: Number(d.weightKg), quality: d.quality,
      acidityPercent: d.acidityPercent === null || (d.acidityPercent as unknown) === '' ? null : Number(d.acidityPercent),
      notes: d.notes.trim() || null,
      availableCapacityKg: d.availableCapacityKg === null || (d.availableCapacityKg as unknown) === '' ? null : Number(d.availableCapacityKg),
    }).pipe(finalize(() => this.saving.set(false))).subscribe({
      next: () => {
        this.success.set(`Réception enregistrée : ${Number(d.weightKg).toLocaleString('fr-FR')} kg pour ${d.pressoir.name}.`);
        this.draft.set(null);
        this.load();
      },
      error: (e) => this.modalError.set(this.message(e, 'La réception n’a pas pu être enregistrée.')),
    });
  }

  private message(e: unknown, fallback: string): string {
    if (e instanceof HttpErrorResponse) {
      if (e.status === 0) return 'Backend injoignable sur le port 8080.';
      const body = e.error as { error?: string; message?: string } | null;
      return body?.error || body?.message || fallback;
    }
    return fallback;
  }
}
