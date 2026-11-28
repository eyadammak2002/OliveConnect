import { AfterViewInit, Component, ElementRef, OnDestroy, OnInit, ViewChild, computed, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import { finalize, forkJoin } from 'rxjs';
import { HarvestRequestStatus } from '../../models/harvest-request.model';
import { MaturityStatus } from '../../models/orchard.model';
import { OrchardMapItem, OrchardMapSearchFilters, OrchardMapStatistics } from '../../models/orchard-map.model';
import { AuthService } from '../../services/auth.service';
import { OrchardMapService } from '../../services/orchard-map.service';
import * as L from 'leaflet';

@Component({
  selector: 'app-orchard-map-page',
  imports: [ReactiveFormsModule],
  templateUrl: './orchard-map-page.html',
  styleUrl: './orchard-map-page.css',
})
export class OrchardMapPage implements OnInit, AfterViewInit, OnDestroy {
  @ViewChild('mapElement', { static: true }) private mapElement!: ElementRef<HTMLDivElement>;

  private readonly fb = inject(FormBuilder);
  private readonly authService = inject(AuthService);
  private readonly mapService = inject(OrchardMapService);
  private map?: L.Map;
  private markers?: L.LayerGroup;
  private readonly markerById = new Map<string, L.CircleMarker>();

  readonly allOrchards = signal<OrchardMapItem[]>([]);
  readonly orchards = signal<OrchardMapItem[]>([]);
  readonly selectedOrchard = signal<OrchardMapItem | null>(null);
  readonly statistics = signal<OrchardMapStatistics>({
    totalOrchards: 0,
    pendingHarvestCount: 0,
    optimalMaturityCount: 0,
    urgentAlertCount: 0,
  });
  readonly loading = signal(true);
  readonly searching = signal(false);
  readonly error = signal<string | null>(null);
  readonly isFarmer = this.authService.currentUser()?.role === 'FARMER';
  readonly locatedOrchards = computed(() => this.orchards().filter((orchard) =>
    Number.isFinite(orchard.latitude) && Number.isFinite(orchard.longitude)));
  readonly orchardsWithoutLocation = computed(() => this.orchards().filter((orchard) =>
    !Number.isFinite(orchard.latitude) || !Number.isFinite(orchard.longitude)));
  readonly farmers = computed(() => [...new Map(this.allOrchards()
    .map((orchard) => [orchard.farmerId, orchard.farmerName] as const)).entries()]
    .map(([id, name]) => ({ id, name })));
  readonly varieties = computed(() => [...new Set(this.allOrchards()
    .flatMap((orchard) => orchard.oliveVarieties.split(',').map((variety) => variety.trim()))
    .filter(Boolean))].sort((a, b) => a.localeCompare(b, 'fr')));

  readonly filters = this.fb.nonNullable.group({
    query: [''],
    farmerId: [''],
    variety: [''],
    maturityStatus: ['' as '' | MaturityStatus],
    harvestStatus: ['' as '' | HarvestRequestStatus],
    urgentAlert: [''],
  });

  ngOnInit(): void {
    this.load();
  }

  ngAfterViewInit(): void {
    this.map = L.map(this.mapElement.nativeElement, { scrollWheelZoom: false })
      .setView([34.7406, 10.7603], 9);
    L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
      maxZoom: 18,
      attribution: '&copy; OpenStreetMap contributors',
    }).addTo(this.map);
    this.markers = L.layerGroup().addTo(this.map);
    this.renderMarkers();
  }

  ngOnDestroy(): void {
    this.map?.remove();
  }

  load(): void {
    this.loading.set(true);
    forkJoin({
      orchards: this.mapService.findAll(),
      statistics: this.mapService.statistics(),
    }).pipe(finalize(() => this.loading.set(false))).subscribe({
      next: ({ orchards, statistics }) => {
        this.allOrchards.set(orchards);
        this.orchards.set(orchards);
        this.statistics.set(statistics);
        this.selectedOrchard.set(null);
        this.renderMarkers();
      },
      error: (error: { status?: number }) => this.showError(error),
    });
  }

  applyFilters(): void {
    const raw = this.filters.getRawValue();
    const filters: OrchardMapSearchFilters = {
      query: raw.query || undefined,
      farmerId: raw.farmerId || undefined,
      variety: raw.variety || undefined,
      maturityStatus: raw.maturityStatus || undefined,
      harvestStatus: raw.harvestStatus || undefined,
      urgentAlert: raw.urgentAlert === '' ? undefined : raw.urgentAlert === 'true',
    };
    this.searching.set(true);
    this.error.set(null);
    this.mapService.search(filters).pipe(finalize(() => this.searching.set(false))).subscribe({
      next: (orchards) => {
        this.orchards.set(orchards);
        const selected = this.selectedOrchard();
        this.selectedOrchard.set(selected
          ? orchards.find((orchard) => orchard.id === selected.id) ?? null
          : null);
        this.renderMarkers();
      },
      error: (error: { status?: number }) => this.showError(error),
    });
  }

  resetFilters(): void {
    this.filters.reset({
      query: '',
      farmerId: '',
      variety: '',
      maturityStatus: '',
      harvestStatus: '',
      urgentAlert: '',
    });
    this.load();
  }

  selectOrchard(orchard: OrchardMapItem): void {
    this.selectedOrchard.set(orchard);
    const marker = this.markerById.get(orchard.id);
    if (!this.map || !marker) return;
    this.map.flyTo(marker.getLatLng(), Math.max(this.map.getZoom(), 15), { duration: 0.6 });
    marker.openPopup();
  }

  maturityLabel(status: MaturityStatus): string {
    return {
      UNKNOWN: 'Non renseignée',
      NOT_READY: 'Pas encore mûre',
      OPTIMAL: 'Maturité optimale',
      URGENT: 'Urgente',
    }[status];
  }

  harvestLabel(status: HarvestRequestStatus | null): string {
    if (status === null) return 'Aucune demande';
    return {
      PENDING: 'En attente',
      APPROVED: 'Approuvée',
      SCHEDULED: 'Planifiée',
      CANCELLED: 'Annulée',
      COMPLETED: 'Terminée',
    }[status];
  }

  coordinateLabel(value: number | null): string {
    return value === null ? 'Non renseignée' : value.toFixed(6);
  }

  googleMapsDirectionsUrl(orchard: OrchardMapItem): string | null {
    if (orchard.latitude === null || orchard.longitude === null) return null;
    const destination = `${orchard.latitude},${orchard.longitude}`;
    return `https://www.google.com/maps/dir/?api=1&destination=${encodeURIComponent(destination)}`;
  }

  wazeNavigationUrl(orchard: OrchardMapItem): string | null {
    if (orchard.latitude === null || orchard.longitude === null) return null;
    const destination = `${orchard.latitude},${orchard.longitude}`;
    return `https://www.waze.com/ul?ll=${encodeURIComponent(destination)}&navigate=yes`;
  }

  private renderMarkers(): void {
    if (!this.map || !this.markers) return;
    this.markers.clearLayers();
    this.markerById.clear();
    const located = this.locatedOrchards();
    for (const orchard of located) {
      const color = this.markerColor(orchard);
      const marker = L.circleMarker([orchard.latitude!, orchard.longitude!], {
        radius: 11,
        color,
        weight: 3,
        fillColor: color,
        fillOpacity: 1,
      });
      const popup = document.createElement('div');
      const title = document.createElement('strong');
      title.textContent = orchard.orchardName;
      const location = document.createElement('div');
      location.textContent = `${orchard.farmerName} · ${this.harvestLabel(orchard.harvestStatus)}`;
      popup.append(title, location);
      marker.bindPopup(popup);
      marker.on('click', () => this.selectOrchard(orchard));
      marker.addTo(this.markers);
      this.markerById.set(orchard.id, marker);
    }
    if (located.length === 1) {
      this.map.setView([located[0].latitude!, located[0].longitude!], 13);
    } else if (located.length > 1) {
      this.map.fitBounds(L.latLngBounds(located.map((orchard) =>
        [orchard.latitude!, orchard.longitude!] as L.LatLngTuple)), { padding: [28, 28], maxZoom: 13 });
    }
  }

  private markerColor(orchard: OrchardMapItem): string {
    if (orchard.urgentAlert) return '#c0392b';
    if (orchard.harvestStatus === 'COMPLETED') return '#2e7d32';
    if (orchard.maturityStatus === 'OPTIMAL') return '#e28b22';
    if (orchard.harvestStatus === 'APPROVED' || orchard.harvestStatus === 'SCHEDULED') return '#2474b5';
    return '#7b8288';
  }

  private showError(error: { status?: number }): void {
    this.error.set(error.status === 0
      ? 'Backend injoignable sur le port 8080.'
      : 'Impossible de charger les données de la carte.');
  }
}
