import { TranslatePipe, TranslateEnumPipe } from '../../i18n/i18n.pipes';
import { translate } from '../../i18n/i18n.service';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { Router } from '@angular/router';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { finalize } from 'rxjs';
import { WorkerService } from '../../services/worker.service';
import { AuthService } from '../../services/auth.service';
import { SeasonalWorker, SeasonalWorkerRequest } from '../../models/worker.model';

type AvailabilityFilter = 'all' | 'available' | 'unavailable';

@Component({
  selector: 'app-workers-page',
  imports: [TranslatePipe, TranslateEnumPipe, ReactiveFormsModule],
  templateUrl: './workers-page.html',
  styleUrl: './resources-shared.css',
})
export class WorkersPage implements OnInit {
  private fb = inject(FormBuilder);
  private workerService = inject(WorkerService);
  private authService = inject(AuthService);
  private router = inject(Router);

  // Spécialités d'un ouvrier saisonnier (le chef d'équipe est un rôle de supervision, pas une spécialité).
  readonly skills = [
    'Cueillette',
    'Gaulage',
    'Pose de filets',
    'Opérateur de vibrateur',
    'Manutention et chargement',
    'Conduite de tracteur',
  ];

  // Valeur déjà enregistrée qui n'est pas dans la liste (anciennes données) : proposée en plus, une seule fois.
  readonly legacySkill = signal<string | null>(null);
  readonly skillOptions = computed(() => {
    const legacy = this.legacySkill();
    return legacy ? [...this.skills, legacy] : this.skills;
  });

  readonly workers = signal<SeasonalWorker[]>([]);
  readonly filter = signal<AvailabilityFilter>('all');
  readonly error = signal<string | null>(null);
  readonly editingId = signal<string | null>(null);
  readonly loading = signal(false);
  readonly saving = signal(false);

  readonly availableCount = computed(() => this.workers().filter((w) => w.available).length);
  readonly unavailableCount = computed(() => this.workers().length - this.availableCount());
  readonly visibleWorkers = computed(() => {
    const f = this.filter();
    return this.workers().filter((w) => f === 'all' || (f === 'available') === w.available);
  });

  readonly form = this.fb.nonNullable.group({
    fullName: ['', [Validators.required, Validators.maxLength(120)]],
    phone: ['', [Validators.required, Validators.pattern(/^[0-9+\s]{8,20}$/)]],
    skill: [this.skills[0], Validators.required],
    available: [true],
  });

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.workerService.findAll()
      .pipe(finalize(() => this.loading.set(false)))
      .subscribe({
        next: (list) => this.workers.set(list),
        error: (e) => this.showError(e),
      });
  }

  submit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    if (this.saving()) return;

    const request: SeasonalWorkerRequest = this.form.getRawValue();
    const id = this.editingId();
    const call = id ? this.workerService.update(id, request) : this.workerService.create(request);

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

  edit(worker: SeasonalWorker): void {
    this.editingId.set(worker.id);
    // Comparaison sans tenir compte de la casse : « cueillette » correspond à « Cueillette ».
    const known = this.skills.find((s) => s.toLowerCase() === worker.skill.trim().toLowerCase());
    this.legacySkill.set(known ? null : worker.skill);
    this.form.setValue({
      fullName: worker.fullName,
      phone: worker.phone,
      skill: known ?? worker.skill,
      available: worker.available,
    });
  }

  cancelEdit(): void {
    this.resetForm();
  }

  toggleAvailability(worker: SeasonalWorker): void {
    this.error.set(null);
    this.workerService.update(worker.id, {
      fullName: worker.fullName,
      phone: worker.phone,
      skill: worker.skill,
      available: !worker.available,
    }).subscribe({
      next: () => this.load(),
      error: (e) => this.showError(e),
    });
  }

  remove(worker: SeasonalWorker): void {
    if (!confirm(translate('res.workers.confirmDelete', { name: worker.fullName }))) return;
    this.error.set(null);
    this.workerService.delete(worker.id).subscribe({
      next: () => {
        if (this.editingId() === worker.id) this.resetForm();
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
    this.legacySkill.set(null);
    this.form.reset({ fullName: '', phone: '', skill: this.skills[0], available: true });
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
