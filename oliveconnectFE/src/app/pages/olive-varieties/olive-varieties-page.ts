import { Component, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { finalize } from 'rxjs';
import { OliveVariety } from '../../models/olive-variety.model';
import { OliveVarietyService } from '../../services/olive-variety.service';

@Component({
  selector: 'app-olive-varieties-page',
  imports: [ReactiveFormsModule],
  templateUrl: './olive-varieties-page.html',
  styleUrl: './olive-varieties-page.css',
})
export class OliveVarietiesPage implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly varietyService = inject(OliveVarietyService);

  readonly varieties = signal<OliveVariety[]>([]);
  readonly loading = signal(true);
  readonly saving = signal(false);
  readonly editingId = signal<string | null>(null);
  readonly error = signal<string | null>(null);
  readonly success = signal<string | null>(null);

  readonly form = this.fb.nonNullable.group({
    label: ['', [Validators.required, Validators.maxLength(100)]],
    active: [true],
  });

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.varietyService.findAll()
      .pipe(finalize(() => this.loading.set(false)))
      .subscribe({
        next: (varieties) => this.varieties.set(varieties),
        error: (error) => this.showError(error),
      });
  }

  edit(variety: OliveVariety): void {
    this.error.set(null);
    this.success.set(null);
    this.editingId.set(variety.code);
    this.form.setValue({ label: variety.label, active: variety.active });
  }

  cancelEdit(): void {
    this.editingId.set(null);
    this.form.reset({ label: '', active: true });
  }

  submit(): void {
    this.form.markAllAsTouched();
    if (this.form.invalid || this.saving()) return;

    this.saving.set(true);
    this.error.set(null);
    this.success.set(null);
    const request = this.form.getRawValue();
    const id = this.editingId();
    const operation = id
      ? this.varietyService.update(id, request)
      : this.varietyService.create(request);

    operation.pipe(finalize(() => this.saving.set(false))).subscribe({
      next: () => {
        this.success.set(id ? 'La variété a été mise à jour.' : 'La variété a été ajoutée.');
        this.cancelEdit();
        this.load();
      },
      error: (error) => this.showError(error),
    });
  }

  toggleActive(variety: OliveVariety): void {
    this.error.set(null);
    this.success.set(null);
    this.varietyService.update(variety.code, {
      label: variety.label,
      active: !variety.active,
    }).subscribe({
      next: () => {
        this.success.set(variety.active
          ? 'La variété a été désactivée. Elle reste conservée dans les vergers existants.'
          : 'La variété est de nouveau disponible.');
        this.load();
      },
      error: (error) => this.showError(error),
    });
  }

  private showError(error: { status?: number; error?: { error?: string } }): void {
    if (error.status === 0) {
      this.error.set('Backend injoignable sur le port 8080.');
    } else {
      this.error.set(error.error?.error ?? 'Impossible de traiter le catalogue des variétés.');
    }
  }
}
