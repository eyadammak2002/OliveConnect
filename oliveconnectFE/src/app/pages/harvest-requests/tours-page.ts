import { Component, OnInit, ViewChild, computed, inject, signal } from '@angular/core';
import { DatePipe, DecimalPipe, registerLocaleData } from '@angular/common';
import localeFr from '@angular/common/locales/fr';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { finalize } from 'rxjs';
import { AuthService } from '../../services/auth.service';
import { TourService } from '../../services/tour.service';
import { Tour } from '../../models/tour.model';
import { TourPlanner } from './tour-planner/tour-planner';

registerLocaleData(localeFr, 'fr-TN');

@Component({
  selector: 'app-tours-page',
  imports: [ReactiveFormsModule, DatePipe, DecimalPipe, TourPlanner],
  templateUrl: './tours-page.html',
  styleUrl: './tours-page.css',
})
export class ToursPage implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly auth = inject(AuthService);
  private readonly service = inject(TourService);

  @ViewChild(TourPlanner) private planner?: TourPlanner;

  readonly role = computed(() => this.auth.currentUser()?.role ?? '');
  readonly isManager = computed(() => this.role() === 'COLLECTION_MANAGER');
  readonly isLeader = computed(() => this.role() === 'TEAM_LEADER');
  readonly tours = signal<Tour[]>([]);
  readonly completingId = signal<string | null>(null);
  readonly loading = signal(true);
  readonly error = signal<string | null>(null);
  readonly success = signal<string | null>(null);

  readonly completionForm = this.fb.nonNullable.group({
    harvestedQuantityKg: [0, [Validators.required, Validators.min(0)]],
    notes: [''],
  });

  ngOnInit(): void { this.load(); }

  load(): void {
    this.loading.set(true);
    const tours$ = this.isLeader() ? this.service.findMine() : this.service.findAll();
    tours$.pipe(finalize(() => this.loading.set(false))).subscribe({
      next: (tours) => this.tours.set(tours),
      error: (error) => this.showError(error),
    });
  }

  edit(tour: Tour): void {
    if (tour.status !== 'PLANNED') return;
    this.planner?.edit(tour);
  }

  cancel(tour: Tour): void {
    if (!confirm('Annuler cette tournée et remettre ses demandes en file approuvée ?')) return;
    this.service.cancel(tour.id).subscribe({
      next: () => {
        this.success.set('La tournée a été annulée : ressources et capacité du pressoir libérées.');
        this.load();
        this.planner?.loadCalendar();
      },
      error: (error) => this.showError(error),
    });
  }

  start(tour: Tour): void {
    this.service.start(tour.id).subscribe({
      next: () => { this.success.set('La tournée a démarré.'); this.load(); },
      error: (error) => this.showError(error),
    });
  }

  beginCompletion(tour: Tour): void {
    this.completingId.set(tour.id);
    this.completionForm.reset({ harvestedQuantityKg: 0, notes: '' });
  }

  complete(tour: Tour): void {
    this.completionForm.markAllAsTouched();
    if (this.completionForm.invalid) return;
    const value = this.completionForm.getRawValue();
    this.service.complete(tour.id, Number(value.harvestedQuantityKg), value.notes.trim() || null).subscribe({
      next: () => { this.completingId.set(null); this.success.set('La tournée a été clôturée.'); this.load(); },
      error: (error) => this.showError(error),
    });
  }

  statusLabel(status: Tour['status']): string {
    return { PLANNED: 'Planifiée', IN_PROGRESS: 'En cours', COMPLETED: 'Terminée', CANCELLED: 'Annulée' }[status];
  }

  /** Étapes dans l'ordre de passage (stopOrder), avec repli sur l'ordre des demandes. */
  orderedRequests(tour: Tour): Tour['harvestRequests'] {
    const order = new Map((tour.stops ?? []).map((stop) => [stop.requestId, stop.stopOrder]));
    return [...tour.harvestRequests].sort((a, b) => (order.get(a.id) ?? 0) - (order.get(b.id) ?? 0));
  }

  resourceNames(tour: Tour): string[] {
    const labels: Record<string, string> = { TRACTOR: 'Tracteur', BENNE: 'Benne', EQUIPMENT: 'Matériel', WORKER: '' };
    return (tour.assignedResources ?? []).map((resource) =>
      `${labels[resource.category] ?? ''} ${resource.nameOrMatricule ?? ''}`.trim());
  }

  private showError(error: { status?: number; error?: { error?: string } }): void {
    this.error.set(error.status === 0
      ? 'Backend injoignable sur le port 8080.'
      : error.error?.error ?? 'Impossible de traiter cette tournée.');
  }
}
