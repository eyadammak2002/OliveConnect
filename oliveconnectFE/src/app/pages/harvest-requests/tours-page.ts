import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { DatePipe, DecimalPipe } from '@angular/common';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { finalize } from 'rxjs';
import { AuthService } from '../../services/auth.service';
import { HarvestRequestService } from '../../services/harvest-request.service';
import { TourService } from '../../services/tour.service';
import { TractorService } from '../../services/tractor.service';
import { BenneService } from '../../services/benne.service';
import { WorkerService } from '../../services/worker.service';
import { HarvestRequest } from '../../models/harvest-request.model';
import { TeamLeader, Tour } from '../../models/tour.model';
import { Tractor } from '../../models/tractor.model';
import { Benne } from '../../models/benne.model';
import { SeasonalWorker } from '../../models/worker.model';

@Component({
  selector: 'app-tours-page',
  imports: [ReactiveFormsModule, DatePipe, DecimalPipe],
  templateUrl: './tours-page.html',
  styleUrl: './tours-page.css',
})
export class ToursPage implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly auth = inject(AuthService);
  private readonly harvestRequests = inject(HarvestRequestService);
  private readonly service = inject(TourService);
  private readonly tractorService = inject(TractorService);
  private readonly benneService = inject(BenneService);
  private readonly workerService = inject(WorkerService);

  readonly role = computed(() => this.auth.currentUser()?.role ?? '');
  readonly isManager = computed(() => this.role() === 'COLLECTION_MANAGER');
  readonly isLeader = computed(() => this.role() === 'TEAM_LEADER');
  readonly tours = signal<Tour[]>([]);
  readonly teamLeaders = signal<TeamLeader[]>([]);
  readonly approvedRequests = signal<HarvestRequest[]>([]);
  readonly tractors = signal<Tractor[]>([]);
  readonly bennes = signal<Benne[]>([]);
  readonly workers = signal<SeasonalWorker[]>([]);
  readonly selectedRequestIds = signal<string[]>([]);
  readonly selectedBenneIds = signal<string[]>([]);
  readonly selectedWorkerIds = signal<string[]>([]);
  readonly editingId = signal<string | null>(null);
  readonly completingId = signal<string | null>(null);
  readonly loading = signal(true);
  readonly saving = signal(false);
  readonly error = signal<string | null>(null);
  readonly success = signal<string | null>(null);

  readonly form = this.fb.nonNullable.group({
    scheduledDate: ['', Validators.required],
    teamLeaderId: ['', Validators.required],
    tractorId: [''],
    resourcesSummary: [''],
    notes: [''],
  });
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
    if (this.isManager()) {
      this.service.findTeamLeaders().subscribe({
        next: (leaders) => this.teamLeaders.set(leaders),
        error: (error) => this.showError(error),
      });
      this.harvestRequests.findApproved().subscribe({
        next: (requests) => this.approvedRequests.set(requests),
        error: (error) => this.showError(error),
      });
    }
    this.tractorService.findAll().subscribe({
      next: (items) => this.tractors.set(this.isManager() ? items.filter((item) => item.available) : items),
      error: (error) => this.showError(error),
    });
    this.benneService.findAll().subscribe({
      next: (items) => this.bennes.set(this.isManager() ? items.filter((item) => item.available) : items),
      error: (error) => this.showError(error),
    });
    this.workerService.findAll().subscribe({
      next: (items) => this.workers.set(this.isManager() ? items.filter((item) => item.available) : items),
      error: (error) => this.showError(error),
    });
  }

  toggleRequestSelection(requestId: string, selected: boolean): void {
    this.selectedRequestIds.update((ids) => selected
      ? [...new Set([...ids, requestId])]
      : ids.filter((id) => id !== requestId));
  }

  setSelectedBennes(event: Event): void {
    this.selectedBenneIds.set(this.selectedValues(event));
  }

  setSelectedWorkers(event: Event): void {
    this.selectedWorkerIds.set(this.selectedValues(event));
  }

  submit(): void {
    this.form.markAllAsTouched();
    if (this.form.invalid || !this.selectedRequestIds().length || this.saving()) return;
    this.saving.set(true);
    this.error.set(null);
    const value = this.form.getRawValue();
    const payload = {
      harvestRequestIds: this.selectedRequestIds(),
      scheduledDate: new Date(value.scheduledDate).toISOString(),
      teamLeaderId: value.teamLeaderId,
      tractorId: value.tractorId || null,
      benneIds: this.selectedBenneIds(),
      workerIds: this.selectedWorkerIds(),
      resourcesSummary: value.resourcesSummary.trim() || null,
      notes: value.notes.trim() || null,
    };
    const id = this.editingId();
    const operation = id ? this.service.update(id, payload) : this.service.create(payload);
    operation.pipe(finalize(() => this.saving.set(false))).subscribe({
      next: () => {
        this.success.set(id ? 'La tournée a été mise à jour.' : 'La tournée a été planifiée.');
        this.resetForm();
        this.load();
      },
      error: (error) => this.showError(error),
    });
  }

  edit(tour: Tour): void {
    if (tour.status !== 'PLANNED') return;
    this.approvedRequests.update((requests) => {
      const byId = new Map(requests.map((request) => [request.id, request]));
      for (const request of tour.harvestRequests) byId.set(request.id, request);
      return [...byId.values()];
    });
    this.editingId.set(tour.id);
    this.selectedRequestIds.set([...tour.harvestRequestIds]);
    this.selectedBenneIds.set([...tour.benneIds]);
    this.selectedWorkerIds.set([...tour.workerIds]);
    this.form.reset({
      scheduledDate: this.toLocalDateTime(tour.scheduledDate),
      teamLeaderId: tour.teamLeaderId,
      tractorId: tour.tractorId ?? '',
      resourcesSummary: tour.resourcesSummary ?? '',
      notes: tour.notes ?? '',
    });
    window.scrollTo({ top: 0, behavior: 'smooth' });
  }

  cancel(tour: Tour): void {
    if (!confirm('Annuler cette tournée et remettre ses demandes en file approuvée ?')) return;
    this.service.cancel(tour.id).subscribe({
      next: () => { this.success.set('La tournée a été annulée.'); this.load(); },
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

  resetForm(): void {
    this.editingId.set(null);
    this.selectedRequestIds.set([]);
    this.selectedBenneIds.set([]);
    this.selectedWorkerIds.set([]);
    this.form.reset({ scheduledDate: '', teamLeaderId: '', tractorId: '', resourcesSummary: '', notes: '' });
  }

  statusLabel(status: Tour['status']): string {
    return { PLANNED: 'Planifiée', IN_PROGRESS: 'En cours', COMPLETED: 'Terminée', CANCELLED: 'Annulée' }[status];
  }

  selected(request: HarvestRequest): boolean { return this.selectedRequestIds().includes(request.id); }

  selectedBenne(id: string): boolean { return this.selectedBenneIds().includes(id); }
  selectedWorker(id: string): boolean { return this.selectedWorkerIds().includes(id); }

  resourceNames(tour: Tour): string[] {
    const names: string[] = [];
    const tractor = this.tractors().find((item) => item.id === tour.tractorId);
    if (tractor) names.push(`Tracteur ${tractor.reference}`);
    for (const id of tour.benneIds) {
      const benne = this.bennes().find((item) => item.id === id);
      if (benne) names.push(`Benne ${benne.reference}`);
    }
    for (const id of tour.workerIds) {
      const worker = this.workers().find((item) => item.id === id);
      if (worker) names.push(worker.fullName);
    }
    return names;
  }

  private selectedValues(event: Event): string[] {
    const select = event.target as HTMLSelectElement;
    return Array.from(select.selectedOptions).map((option) => option.value);
  }

  private toLocalDateTime(value: string): string {
    const date = new Date(value);
    const local = new Date(date.getTime() - date.getTimezoneOffset() * 60000);
    return local.toISOString().slice(0, 16);
  }

  private showError(error: { status?: number; error?: { error?: string } }): void {
    this.error.set(error.status === 0
      ? 'Backend injoignable sur le port 8080.'
      : error.error?.error ?? 'Impossible de traiter cette tournée.');
  }
}