import { TranslatePipe } from '../../i18n/i18n.pipes';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { finalize } from 'rxjs';
import { AgriculturalStatus, FarmerProfile, FarmerProfileRequest } from '../../models/farmer-profile.model';
import { AuthService } from '../../services/auth.service';
import { FarmerProfileService } from '../../services/farmer-profile.service';

@Component({
  selector: 'app-farmers-page',
  imports: [TranslatePipe, ReactiveFormsModule],
  templateUrl: './farmers-page.html',
  styleUrl: './farmers-page.css',
})
export class FarmersPage implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly profileService = inject(FarmerProfileService);
  private readonly authService = inject(AuthService);

  readonly isAdmin = computed(() => this.authService.currentUser()?.role === 'ADMIN');
  readonly profiles = signal<FarmerProfile[]>([]);
  readonly selectedId = signal<string | null>(null);
  readonly loading = signal(true);
  readonly saving = signal(false);
  readonly error = signal<string | null>(null);
  readonly success = signal<string | null>(null);

  readonly form = this.fb.nonNullable.group({
    firstName: ['', [Validators.required, Validators.maxLength(100)]],
    lastName: ['', [Validators.required, Validators.maxLength(100)]],
    phone: ['', [Validators.required, Validators.maxLength(32)]],
    agriculturalStatus: ['OWNER' as AgriculturalStatus, Validators.required],
    farmName: ['', [Validators.required, Validators.maxLength(150)]],
    governorate: ['', [Validators.required, Validators.maxLength(100)]],
    delegation: ['', [Validators.required, Validators.maxLength(100)]],
    farmAddress: ['', [Validators.required, Validators.maxLength(250)]],
    totalAreaHectares: [1, [Validators.required, Validators.min(0.01), Validators.max(99999999)]],
    orchardCount: [1, [Validators.required, Validators.min(1), Validators.max(10000)]],
    oliveVarieties: ['', [Validators.required, Validators.maxLength(500)]],
    oliveTreeCount: [1, [Validators.required, Validators.min(1), Validators.max(10000000)]],
  });

  ngOnInit(): void {
    if (this.isAdmin()) {
      this.loadAll();
    } else {
      this.loadMine();
    }
  }

  loadAll(): void {
    this.loading.set(true);
    this.profileService.findAll()
      .pipe(finalize(() => this.loading.set(false)))
      .subscribe({
        next: (profiles) => {
          this.profiles.set(profiles);
          if (profiles.length > 0) this.select(profiles[0]);
          else this.selectedId.set(null);
        },
        error: (error) => this.showError(error),
      });
  }

  loadMine(): void {
    this.loading.set(true);
    this.profileService.findMine()
      .pipe(finalize(() => this.loading.set(false)))
      .subscribe({
        next: (profile) => {
          this.profiles.set([profile]);
          this.select(profile);
        },
        error: (error) => this.showError(error),
      });
  }

  select(profile: FarmerProfile): void {
    this.selectedId.set(profile.userId);
    this.error.set(null);
    this.success.set(null);
    this.form.reset({
      firstName: profile.firstName ?? '',
      lastName: profile.lastName ?? '',
      phone: profile.phone ?? '',
      agriculturalStatus: profile.agriculturalStatus ?? 'OWNER',
      farmName: profile.farmName ?? '',
      governorate: profile.governorate ?? '',
      delegation: profile.delegation ?? '',
      farmAddress: profile.farmAddress ?? '',
      totalAreaHectares: profile.totalAreaHectares ?? 1,
      orchardCount: profile.orchardCount ?? 1,
      oliveVarieties: profile.oliveVarieties ?? '',
      oliveTreeCount: profile.oliveTreeCount ?? 1,
    });
  }

  selectedProfile(): FarmerProfile | undefined {
    return this.profiles().find((profile) => profile.userId === this.selectedId());
  }

  submit(): void {
    this.form.markAllAsTouched();
    if (this.form.invalid || this.saving()) return;
    const raw = this.form.getRawValue();
    const request: FarmerProfileRequest = {
      ...raw,
      totalAreaHectares: Number(raw.totalAreaHectares),
      orchardCount: Number(raw.orchardCount),
      oliveTreeCount: Number(raw.oliveTreeCount),
    };
    const selectedId = this.selectedId();
    if (this.isAdmin() && !selectedId) return;

    this.error.set(null);
    this.success.set(null);
    this.saving.set(true);
    const operation = this.isAdmin() && selectedId
      ? this.profileService.update(selectedId, request)
      : this.profileService.updateMine(request);
    operation.pipe(finalize(() => this.saving.set(false))).subscribe({
      next: (profile) => {
        this.profiles.update((items) => items.map((item) =>
          item.userId === profile.userId ? profile : item));
        this.select(profile);
        this.success.set('farmers.saved');
      },
      error: (error) => this.showError(error),
    });
  }

  private showError(error: { status?: number; error?: Record<string, unknown> }): void {
    if (error.status === 0) {
      this.error.set('common.errors.unreachable');
      return;
    }
    const body = error.error;
    this.error.set(body ? Object.values(body).join(' | ') : 'farmers.errLoad');
  }
}
