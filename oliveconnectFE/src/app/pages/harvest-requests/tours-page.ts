import { TranslatePipe, LocaleNumberPipe, LocaleDatePipe } from '../../i18n/i18n.pipes';
import { Component, OnInit, ViewChild, computed, inject, signal } from '@angular/core';
import { enumLabel, translate } from '../../i18n/i18n.service';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { finalize } from 'rxjs';
import { AuthService } from '../../services/auth.service';
import { TourService } from '../../services/tour.service';
import { Tour } from '../../models/tour.model';
import { TourPlanner } from './tour-planner/tour-planner';

@Component({
  selector: 'app-tours-page',
  imports: [TranslatePipe, LocaleNumberPipe, LocaleDatePipe, ReactiveFormsModule, TourPlanner],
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
    if (!confirm(translate('toursPage.confirmCancel'))) return;
    this.service.cancel(tour.id).subscribe({
      next: () => {
        this.success.set('toursPage.cancelled');
        this.load();
        this.planner?.loadCalendar();
      },
      error: (error) => this.showError(error),
    });
  }

  start(tour: Tour): void {
    this.service.start(tour.id).subscribe({
      next: () => { this.success.set('toursPage.started'); this.load(); },
      error: (error) => this.showError(error),
    });
  }

  beginCompletion(tour: Tour): void {
    this.completingId.set(tour.id);
    // Les saisies par verger font foi : leur somme est reprise et non modifiable (le serveur applique la même règle).
    const recorded = (tour.stops ?? []).filter((s) => s.harvestedQuantity !== null && s.harvestedQuantity !== undefined);
    const total = recorded.reduce((sum, s) => sum + (s.harvestedQuantity ?? 0), 0);
    this.completionForm.reset({ harvestedQuantityKg: Math.round(total), notes: '' });
    const control = this.completionForm.controls.harvestedQuantityKg;
    if (recorded.length) control.disable(); else control.enable();
  }

  complete(tour: Tour): void {
    this.completionForm.markAllAsTouched();
    if (this.completionForm.invalid) return;
    const value = this.completionForm.getRawValue();   // valeur reprise même si le champ est verrouillé
    this.service.complete(tour.id, Number(value.harvestedQuantityKg), value.notes.trim() || null).subscribe({
      next: () => { this.completingId.set(null); this.success.set('toursPage.closed'); this.load(); },
      error: (error) => this.showError(error),
    });
  }

  statusLabel(status: Tour['status']): string {
    return { PLANNED: enumLabel('tourStatus', 'PLANNED'), IN_PROGRESS: enumLabel('tourStatus', 'IN_PROGRESS'), COMPLETED: enumLabel('tourStatus', 'COMPLETED'), CANCELLED: enumLabel('tourStatus', 'CANCELLED') }[status];
  }

  /** Étapes dans l'ordre de passage (stopOrder), avec repli sur l'ordre des demandes. */
  orderedRequests(tour: Tour): Tour['harvestRequests'] {
    const order = new Map((tour.stops ?? []).map((stop) => [stop.requestId, stop.stopOrder]));
    return [...tour.harvestRequests].sort((a, b) => (order.get(a.id) ?? 0) - (order.get(b.id) ?? 0));
  }

  resourceNames(tour: Tour): string[] {
    const labels: Record<string, string> = { TRACTOR: translate('supervision.tractor'), BENNE: translate('supervision.benne'), EQUIPMENT: translate('nav.equipment'), WORKER: '' };
    return (tour.assignedResources ?? []).map((resource) =>
      `${labels[resource.category] ?? ''} ${resource.nameOrMatricule ?? ''}`.trim());
  }

  private showError(error: { status?: number; error?: { error?: string } }): void {
    this.error.set(error.status === 0
      ? 'common.errors.unreachable'
      : error.error?.error ?? 'toursPage.error');
  }
}
