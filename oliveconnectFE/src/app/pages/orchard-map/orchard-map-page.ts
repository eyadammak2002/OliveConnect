import { AfterViewInit, Component, ElementRef, OnDestroy, OnInit, ViewChild, computed, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import { finalize, forkJoin } from 'rxjs';
import { HarvestRequestStatus } from '../../models/harvest-request.model';
import { MaturityStatus } from '../../models/orchard.model';
import { OrchardMapItem, OrchardMapSearchFilters, OrchardMapStatistics } from '../../models/orchard-map.model';
import { AuthService } from '../../services/auth.service';
import { OrchardMapService } from '../../services/orchard-map.service';
import * as L from 'leaflet';
import { CalendarClock, Check, Clock, LucideIconData, Ruler, Sprout, TriangleAlert, User } from 'lucide-angular';
import { OC_MAP_COLORS, OC_POPUP_OPTIONS, createOliveMap, ocMarkerIcon, ocPopup } from '../../components/olive-map/olive-map';

/** Catégorie d'affichage d'un verger (même priorité que la légende). */
type MarkerKind = 'URGENT' | 'COMPLETED' | 'OPTIMAL' | 'PLANNED' | 'PENDING';
const MARKER_STYLE: Record<MarkerKind, { color: string; icon: LucideIconData }> = {
  URGENT: { color: OC_MAP_COLORS.red, icon: TriangleAlert },
  COMPLETED: { color: OC_MAP_COLORS.green, icon: Check },
  OPTIMAL: { color: OC_MAP_COLORS.orange, icon: Sprout },
  PLANNED: { color: OC_MAP_COLORS.blue, icon: CalendarClock },
  PENDING: { color: OC_MAP_COLORS.grey, icon: Clock },
};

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
  private readonly markerById = new Map<string, L.Marker>();
  readonly markerColors = Object.fromEntries(
    Object.entries(MARKER_STYLE).map(([kind, style]) => [kind, style.color])) as Record<MarkerKind, string>;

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
    this.map = createOliveMap(this.mapElement.nativeElement, {
      center: [34.7406, 10.7603],
      zoom: 9,
      recenter: { title: 'Recentrer sur les vergers affichés', onClick: () => this.fitToMarkers() },
    });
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
      const style = MARKER_STYLE[this.markerKind(orchard)];
      const marker = L.marker([orchard.latitude!, orchard.longitude!], {
        icon: ocMarkerIcon({ color: style.color, icon: style.icon }),
        title: orchard.orchardName,
        alt: orchard.orchardName,
        riseOnHover: true,
      });
      marker.bindPopup(() => this.popup(orchard, style.color, style.icon), OC_POPUP_OPTIONS);
      marker.on('click', () => this.selectOrchard(orchard));
      marker.addTo(this.markers);
      this.markerById.set(orchard.id, marker);
    }
    this.fitToMarkers();
  }

  private fitToMarkers(): void {
    if (!this.map) return;
    const located = this.locatedOrchards();
    if (located.length === 1) {
      this.map.setView([located[0].latitude!, located[0].longitude!], 15);
    } else if (located.length > 1) {
      this.map.fitBounds(L.latLngBounds(located.map((orchard) =>
        [orchard.latitude!, orchard.longitude!] as L.LatLngTuple)), { padding: [48, 48], maxZoom: 15 });
    }
  }

  private popup(orchard: OrchardMapItem, color: string, icon: LucideIconData): HTMLElement {
    const rows = [
      { icon: User, label: 'Agriculteur', value: orchard.farmerName },
      { icon: Sprout, label: 'Maturité', value: this.maturityLabel(orchard.maturityStatus) },
    ];
    if (orchard.oliveVarieties) rows.push({ icon: Sprout, label: 'Variétés', value: orchard.oliveVarieties });
    if (Number.isFinite(orchard.area)) rows.push({ icon: Ruler, label: 'Surface', value: `${orchard.area} ha` });
    return ocPopup({
      kicker: 'Verger',
      title: orchard.orchardName,
      color,
      icon,
      badge: { label: this.harvestLabel(orchard.harvestStatus), color },
      rows,
      footer: orchard.urgentAlert ? (orchard.alerts.length ? orchard.alerts.join(' · ') : 'Alerte urgente') : undefined,
    });
  }

  private markerKind(orchard: OrchardMapItem): MarkerKind {
    if (orchard.urgentAlert) return 'URGENT';
    if (orchard.harvestStatus === 'COMPLETED') return 'COMPLETED';
    if (orchard.maturityStatus === 'OPTIMAL') return 'OPTIMAL';
    if (orchard.harvestStatus === 'APPROVED' || orchard.harvestStatus === 'SCHEDULED') return 'PLANNED';
    return 'PENDING';
  }

  private showError(error: { status?: number }): void {
    this.error.set(error.status === 0
      ? 'Backend injoignable sur le port 8080.'
      : 'Impossible de charger les données de la carte.');
  }
}
