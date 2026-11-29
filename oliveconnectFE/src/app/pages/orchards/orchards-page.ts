import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { DecimalPipe } from '@angular/common';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { LocationPicker } from '../../components/location-picker/location-picker';
import { OrchardService } from '../../services/orchard.service';
import {
  MaturityStatus,
  OliveVarietyOption,
  Orchard,
  OrchardRequest,
  OrchardStatus,
} from '../../models/orchard.model';

@Component({
  selector: 'app-orchards-page',
  imports: [ReactiveFormsModule, DecimalPipe, LocationPicker],
  templateUrl: './orchards-page.html',
  styleUrl: './orchards-page.css',
})
export class OrchardsPage implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly orchardService = inject(OrchardService);

  readonly orchards = signal<Orchard[]>([]);
  readonly filteredOrchards = computed(() => {
    const query = this.searchQuery().trim().toLocaleLowerCase('fr');
    if (!query) return this.orchards();
    return this.orchards().filter((orchard) =>
      [
        orchard.name,
        orchard.governorate,
        orchard.delegation,
        orchard.address,
        orchard.oliveVarieties,
      ].some((value) => value.toLocaleLowerCase('fr').includes(query)));
  });
  readonly totalArea = computed(() =>
    this.orchards().reduce((total, orchard) => total + Number(orchard.area), 0));
  readonly totalTrees = computed(() =>
    this.orchards().reduce((total, orchard) => total + orchard.oliveTreeCount, 0));
  readonly urgentCount = computed(() =>
    this.orchards().filter((orchard) => orchard.maturityStatus === 'URGENT').length);
  readonly editingId = signal<string | null>(null);
  readonly error = signal<string | null>(null);
  readonly saving = signal(false);
  readonly loading = signal(true);
  readonly varietiesLoading = signal(true);
  readonly locating = signal(false);
  readonly gpsAccuracy = signal<number | null>(null);
  readonly oliveVarieties = signal<OliveVarietyOption[]>([]);
  readonly searchQuery = signal('');

  readonly form = this.fb.nonNullable.group({
    name: ['', [Validators.required, Validators.maxLength(150)]],
    governorate: ['', [Validators.required, Validators.maxLength(100)]],
    delegation: ['', [Validators.required, Validators.maxLength(100)]],
    address: ['', [Validators.required, Validators.maxLength(250)]],
    latitude: [null as number | null, [Validators.required, Validators.min(-90), Validators.max(90)]],
    longitude: [null as number | null, [Validators.required, Validators.min(-180), Validators.max(180)]],
    area: [0, [Validators.required, Validators.min(0.01)]],
    oliveVarieties: this.fb.nonNullable.control<string[]>([], Validators.required),
    oliveTreeCount: [1, [Validators.required, Validators.min(1)]],
    orchardStatus: ['ACTIVE' as OrchardStatus, Validators.required],
    maturityStatus: ['UNKNOWN' as MaturityStatus, Validators.required],
  });

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.error.set(null);
    this.loading.set(true);
    this.orchardService.findMine().subscribe({
      next: (orchards) => {
        this.orchards.set(orchards);
        this.loading.set(false);
      },
      error: (response) => {
        this.loading.set(false);
        this.showError(response);
      },
    });
    this.varietiesLoading.set(true);
    this.orchardService.findOliveVarieties().subscribe({
      next: (varieties) => {
        this.oliveVarieties.set(varieties);
        this.varietiesLoading.set(false);
      },
      error: (response) => {
        this.varietiesLoading.set(false);
        this.showError(response);
      },
    });
  }

  edit(orchard: Orchard): void {
    this.editingId.set(orchard.id);
    this.error.set(null);
    this.form.reset({
      name: orchard.name,
      governorate: orchard.governorate,
      delegation: orchard.delegation,
      address: orchard.address,
      latitude: orchard.latitude,
      longitude: orchard.longitude,
      area: orchard.area,
      oliveVarieties: this.varietyCodesFromSavedValue(orchard.oliveVarieties),
      oliveTreeCount: orchard.oliveTreeCount,
      orchardStatus: orchard.orchardStatus,
      maturityStatus: orchard.maturityStatus,
    });
    this.gpsAccuracy.set(null);
  }

  hasPosition(): boolean {
    const { latitude, longitude } = this.form.controls;
    return latitude.value !== null && longitude.value !== null
      && latitude.valid && longitude.valid;
  }

  onPositionChange(position: { latitude: number; longitude: number }): void {
    this.form.patchValue(position);
    this.gpsAccuracy.set(null);
  }

  readCurrentPosition(): void {
    this.error.set(null);
    this.gpsAccuracy.set(null);
    if (!navigator.geolocation) {
      this.error.set('La géolocalisation n’est pas disponible dans ce navigateur.');
      return;
    }

    this.locating.set(true);
    navigator.geolocation.getCurrentPosition(
      ({ coords }) => {
        this.form.patchValue({
          latitude: coords.latitude,
          longitude: coords.longitude,
        });
        this.gpsAccuracy.set(coords.accuracy);
        this.locating.set(false);
      },
      (error: GeolocationPositionError) => {
        this.locating.set(false);
        if (error.code === error.PERMISSION_DENIED) {
          this.error.set('Autorisez l’accès à la position dans votre navigateur, puis réessayez.');
        } else if (error.code === error.POSITION_UNAVAILABLE) {
          this.error.set('Position GPS indisponible. Vérifiez le GPS et réessayez.');
        } else {
          this.error.set('La mesure GPS a expiré. Réessayez dans un endroit dégagé.');
        }
      },
      { enableHighAccuracy: true, maximumAge: 0, timeout: 20000 },
    );
  }

  /**
   * L'API accepte au plus 7 décimales (@Digits(fraction = 7), précision ≈ 1 cm),
   * alors que la carte et le GPS en fournissent une quinzaine.
   */
  private roundCoordinate(value: number | string | null): number | null {
    if (value === null || value === '') return null;
    return Math.round(Number(value) * 1e7) / 1e7;
  }

  isVarietySelected(code: string): boolean {
    return this.form.controls.oliveVarieties.value.includes(code);
  }

  /** Sélection multiple des variétés par cases à cocher. */
  toggleVariety(code: string): void {
    const control = this.form.controls.oliveVarieties;
    const current = control.value;
    control.setValue(current.includes(code) ? current.filter((c) => c !== code) : [...current, code]);
    control.markAsTouched();
  }

  googleMapsDirectionsUrl(orchard: Pick<Orchard, 'latitude' | 'longitude'>): string | null {
    if (orchard.latitude === null || orchard.longitude === null) return null;
    const destination = `${orchard.latitude},${orchard.longitude}`;
    return `https://www.google.com/maps/dir/?api=1&destination=${encodeURIComponent(destination)}`;
  }

  wazeNavigationUrl(orchard: Pick<Orchard, 'latitude' | 'longitude'>): string | null {
    if (orchard.latitude === null || orchard.longitude === null) return null;
    const destination = `${orchard.latitude},${orchard.longitude}`;
    return `https://www.waze.com/ul?ll=${encodeURIComponent(destination)}&navigate=yes`;
  }

  cancelEdit(): void {
    this.editingId.set(null);
    this.error.set(null);
    this.form.reset({
      name: '',
      governorate: '',
      delegation: '',
      address: '',
      latitude: null,
      longitude: null,
      area: 0,
      oliveVarieties: [],
      oliveTreeCount: 1,
      orchardStatus: 'ACTIVE',
      maturityStatus: 'UNKNOWN',
    });
    this.gpsAccuracy.set(null);
  }

  submit(): void {
    this.form.markAllAsTouched();
    if (this.form.invalid || this.saving()) return;
    this.saving.set(true);
    this.error.set(null);
    const raw = this.form.getRawValue();
    const request: OrchardRequest = {
      ...raw,
      oliveVarieties: raw.oliveVarieties,
      latitude: this.roundCoordinate(raw.latitude),
      longitude: this.roundCoordinate(raw.longitude),
      // L'API accepte 2 décimales (@Digits(fraction = 2)) et un nombre entier d'oliviers.
      area: Math.round(Number(raw.area) * 100) / 100,
      oliveTreeCount: Math.round(Number(raw.oliveTreeCount)),
    };
    const id = this.editingId();
    const operation = id
      ? this.orchardService.update(id, request)
      : this.orchardService.create(request);

    operation.subscribe({
      next: () => {
        this.saving.set(false);
        this.cancelEdit();
        this.load();
      },
      error: (response) => {
        this.saving.set(false);
        this.showError(response);
      },
    });
  }

  remove(orchard: Orchard): void {
    if (!confirm(`Supprimer le verger « ${orchard.name} » ?`)) return;
    this.orchardService.delete(orchard.id).subscribe({
      next: () => this.load(),
      error: (response) => this.showError(response),
    });
  }

  maturityLabel(status: MaturityStatus): string {
    return {
      UNKNOWN: 'Non évaluée',
      NOT_READY: 'Pas encore mûres',
      OPTIMAL: 'Prêtes à récolter',
      URGENT: 'Récolte prioritaire',
    }[status];
  }

  statusLabel(status: OrchardStatus): string {
    return {
      ACTIVE: 'En exploitation',
      INACTIVE: 'En pause',
      HARVESTING: 'Récolte en cours',
    }[status];
  }

  private showError(response: { status?: number; error?: { error?: string } }): void {
    if (response.status === 0) {
      this.error.set('Backend injoignable sur le port 8080.');
    } else {
      this.error.set(response.error?.error ?? 'Impossible de traiter le verger.');
    }
  }

  private varietyCodesFromSavedValue(value: string): string[] {
    const savedNames = value.split(',').map((name) => name.trim().toLocaleLowerCase('fr'));
    return this.oliveVarieties()
      .filter((variety) => savedNames.includes(variety.label.toLocaleLowerCase('fr'))
        || savedNames.includes(variety.code.toLocaleLowerCase('fr')))
      .map((variety) => variety.code);
  }
}
