import { TranslatePipe, LocaleDatePipe } from '../../i18n/i18n.pipes';
import {
  AfterViewInit, Component, ElementRef, OnDestroy, OnInit, ViewChild, computed, effect, inject, signal, untracked,
} from '@angular/core';
import { enumLabel, locale, translate } from '../../i18n/i18n.service';
import { HttpErrorResponse } from '@angular/common/http';
import * as L from 'leaflet';
import {
  Calendar, CalendarClock, Check, Clock, LucideIconData, MapPin, Scale, Truck, User,
} from 'lucide-angular';
import {
  CollectionOperation, CollectionPeriod, CollectionPoint, CollectionShare, CollectionStatus, CollectionSupervision,
} from '../../models/collection-supervision.model';
import { TourStatus } from '../../models/tour.model';
import { CollectionSupervisionService } from '../../services/collection-supervision.service';

type DistributionView = 'ORCHARD' | 'REGION' | 'STATUS';
export type MapFilter = 'ALL' | CollectionStatus;
type BaseLayer = 'SATELLITE' | 'PLAN';
/** État affiché par-dessus la carte (null : carte et marqueurs). */
type MapState = 'LOADING' | 'ERROR' | 'EMPTY_PERIOD' | 'NO_COORDINATES' | 'EMPTY_FILTER' | null;

interface DonutSegment {
  key: string;
  label: string;
  value: number;
  percent: number;
  color: string;
}

/**
 * Marqueur : collectes d'un même statut situées aux mêmes coordonnées réelles. Quand plusieurs statuts
 * partagent un lieu, seuls les pictogrammes sont décalés à l'écran (offsetX, en pixels) ; la position
 * géographique reste celle du verger.
 */
export interface MarkerGroup {
  key: string;
  lat: number;
  lng: number;
  status: CollectionStatus;
  points: CollectionPoint[];
  offsetX: number;
}

const STATUSES: CollectionStatus[] = ['COMPLETED', 'IN_PROGRESS', 'PLANNED'];
/** Couleurs des statuts : mêmes teintes sur la carte, la légende, le donut et les badges. */
export const STATUS_COLORS: Record<CollectionStatus, string> = {
  COMPLETED: '#3f8f3a',
  IN_PROGRESS: '#ee8a1c',
  PLANNED: '#2f74c0',
};
const STATUS_LUCIDE: Record<CollectionStatus, LucideIconData> = {
  COMPLETED: Check,
  IN_PROGRESS: Truck,
  PLANNED: CalendarClock,
};
/** Couleurs du donut (mêmes que le suivi des récoltes) ; gris réservés aux regroupements. */
const SHARE_COLORS = ['#2a6b3c', '#8db85a', '#4a8a35', '#a5c35a', '#5e7f22'];
const OTHERS_COLOR = '#9aa79c';
const UNALLOCATED_COLOR = '#d3d8d0';
const MAX_SHARES = SHARE_COLORS.length;
const RECENT_PREVIEW = 4;
const POPUP_MAX_ITEMS = 4;
/** Actualisation silencieuse des données (supervision en temps réel). */
const REFRESH_MS = 60_000;
/** Vue d'attente avant l'arrivée des données (Sahel / Sfax, comme la carte des vergers) ; jamais utilisée pour placer un marqueur. */
const WAITING_CENTER: L.LatLngTuple = [34.7406, 10.7603];
const WAITING_ZOOM = 8;
/** Zoom d'une collecte isolée et zoom maximal d'un recadrage : parcelles lisibles sur l'imagerie. */
const SINGLE_ZOOM = 16;
const FIT_MAX_ZOOM = 16;
const MARKER_SIZE = 40;
const MARKER_SPACING = 30;
const SVG_NS = 'http://www.w3.org/2000/svg';

/** Coordonnées exploitables : nombres finis dans les bornes WGS84, hors (0, 0) qui signale une valeur par défaut. */
export function isLocated(point: Pick<CollectionPoint, 'latitude' | 'longitude'>): boolean {
  const { latitude: lat, longitude: lng } = point;
  return typeof lat === 'number' && typeof lng === 'number' && Number.isFinite(lat) && Number.isFinite(lng)
    && Math.abs(lat) <= 90 && Math.abs(lng) <= 180 && !(lat === 0 && lng === 0);
}

/** SVG Lucide construit en DOM à partir des données d'icône de lucide-angular. */
function lucideSvg(icon: LucideIconData, size = 18, strokeWidth = 2): SVGSVGElement {
  const svg = document.createElementNS(SVG_NS, 'svg');
  const attributes: Record<string, string> = {
    viewBox: '0 0 24 24', width: String(size), height: String(size), fill: 'none', stroke: 'currentColor',
    'stroke-width': String(strokeWidth), 'stroke-linecap': 'round', 'stroke-linejoin': 'round', 'aria-hidden': 'true',
  };
  Object.entries(attributes).forEach(([name, value]) => svg.setAttribute(name, value));
  for (const [tag, attrs] of icon as unknown as [string, Record<string, string | number>][]) {
    const child = document.createElementNS(SVG_NS, tag);
    Object.entries(attrs).forEach(([name, value]) => { if (name !== 'key') child.setAttribute(name, String(value)); });
    svg.append(child);
  }
  return svg;
}

@Component({
  selector: 'app-collection-supervision-page',
  imports: [TranslatePipe, LocaleDatePipe],
  templateUrl: './collection-supervision-page.html',
  // Styles du tableau de bord administrateur et du suivi des récoltes réutilisés, puis spécificités de la page.
  styleUrls: [
    '../admin-dashboard/admin-dashboard-page.css',
    '../harvest-monitoring/harvest-monitoring-page.css',
    './collection-supervision-page.css',
  ],
})
export class CollectionSupervisionPage implements OnInit, AfterViewInit, OnDestroy {
  private readonly api = inject(CollectionSupervisionService);

  @ViewChild('mapElement', { static: true }) private mapElement!: ElementRef<HTMLDivElement>;
  private map?: L.Map;
  private markerLayer?: L.LayerGroup;
  private baseLayers?: Record<BaseLayer, L.TileLayer>;
  private labelsLayer?: L.TileLayer;
  private layerButtons: { base: Partial<Record<BaseLayer, HTMLButtonElement>>; labels?: HTMLButtonElement } = { base: {} };
  private resizeObserver?: ResizeObserver;
  private refreshTimer?: ReturnType<typeof setInterval>;
  private requestId = 0;
  /** Recadrage au premier affichage, au changement de période et au changement de filtre. */
  private fitPending = true;
  private markersSignature = '';

  readonly periodOptions: { value: number; label: string }[] = [
    { value: 7, get label() { return translate('supervision.p7'); } },
    { value: 30, get label() { return translate('supervision.p30'); } },
    { value: 90, get label() { return translate('supervision.p90'); } },
  ];
  readonly distributionOptions: { value: DistributionView; label: string }[] = [
    { value: 'ORCHARD', get label() { return translate('stats.col.orchard'); } },
    { value: 'REGION', get label() { return translate('charts.ranking.region'); } },
    { value: 'STATUS', get label() { return translate('common.status'); } },
  ];
  readonly statuses = STATUSES;
  readonly mapFilters: { value: MapFilter; label: string }[] = [
    { value: 'ALL', get label() { return translate('map.all'); } },
    { value: 'IN_PROGRESS', get label() { return enumLabel('tourStatusPlural', 'IN_PROGRESS'); } },
    { value: 'COMPLETED', get label() { return enumLabel('tourStatusPlural', 'COMPLETED'); } },
    { value: 'PLANNED', get label() { return enumLabel('tourStatusPlural', 'PLANNED'); } },
  ];
  readonly statusColors = STATUS_COLORS;

  readonly days = signal(7);
  readonly data = signal<CollectionSupervision | null>(null);
  readonly loading = signal(true);
  readonly error = signal('');
  readonly distributionView = signal<DistributionView>('ORCHARD');
  /** Source unique du filtre de la carte (barre de filtres et légende). */
  readonly mapFilter = signal<MapFilter>('ALL');
  readonly baseLayer = signal<BaseLayer>('SATELLITE');
  readonly showAllOperations = signal(false);
  readonly hoverIndex = signal<number | null>(null);

  readonly periodLabel = computed(() => this.periodOptions.find((option) => option.value === this.days())?.label ?? translate('supervision.nDays', { count: this.days() }));

  /* ----- KPI ----- */
  readonly summary = computed(() => this.data()?.summary ?? null);
  readonly completedTrend = computed(() => {
    const summary = this.summary();
    return summary ? this.trend(summary.completedCount, summary.previousCompletedCount) : null;
  });
  readonly quantityTrend = computed(() => {
    const summary = this.summary();
    return summary ? this.trend(summary.collectedKg, summary.previousCollectedKg) : null;
  });

  /* ----- Carte : données ----- */
  readonly points = computed(() => this.data()?.points ?? []);
  readonly locatedPoints = computed(() => this.points().filter(isLocated));
  readonly unlocatedCount = computed(() => this.points().length - this.locatedPoints().length);
  /** Collectes géolocalisées par statut : ce que la carte peut réellement afficher. */
  readonly statusCounts = computed(() => {
    const counts: Record<CollectionStatus, number> = { COMPLETED: 0, IN_PROGRESS: 0, PLANNED: 0 };
    this.locatedPoints().forEach((point) => counts[point.status]++);
    return counts;
  });
  readonly visiblePoints = computed(() => {
    const filter = this.mapFilter();
    const located = this.locatedPoints();
    return filter === 'ALL' ? located : located.filter((point) => point.status === filter);
  });
  readonly markerGroups = computed(() => this.groupMarkers(this.visiblePoints()));
  readonly mapState = computed<MapState>(() => {
    const data = this.data();
    if (this.loading() && !data) return 'LOADING';
    if (this.error() && !data) return 'ERROR';
    if (!data) return 'LOADING';
    if (!this.points().length) return 'EMPTY_PERIOD';
    if (!this.locatedPoints().length) return 'NO_COORDINATES';
    if (!this.visiblePoints().length) return 'EMPTY_FILTER';
    return null;
  });

  /* ----- Répartition ----- */
  readonly donut = computed(() => {
    const distribution = this.data()?.distribution;
    const view = this.distributionView();
    const empty = { total: 0, unit: view === 'STATUS' ? 'collectes' : 'kg', segments: [] as DonutSegment[], background: '' };
    if (!distribution) return empty;
    let segments: DonutSegment[];
    let total: number;
    if (view === 'STATUS') {
      total = distribution.byStatus.reduce((sum, share) => sum + share.value, 0);
      segments = distribution.byStatus.filter((share) => share.value > 0).map((share) => ({
        key: share.key, label: this.legendLabel(share.key as CollectionStatus) ?? share.label ?? share.key, value: share.value, percent: share.percent,
        color: STATUS_COLORS[share.key as CollectionStatus] ?? OTHERS_COLOR,
      }));
    } else {
      total = distribution.totalKg;
      const shares = view === 'ORCHARD' ? distribution.byOrchard : distribution.byRegion;
      const fallback = view === 'ORCHARD' ? translate('stats.unnamedOrchard') : translate('supervision.noRegion');
      segments = this.topShares(shares, total, fallback, view === 'ORCHARD' ? translate('supervision.orchardsNoun') : translate('supervision.regionsNoun'));
      if (distribution.unallocatedKg > 0) {
        segments.push({
          key: 'unallocated', label: translate('monitoring.unallocated'), value: distribution.unallocatedKg,
          percent: this.percent(distribution.unallocatedKg, total), color: UNALLOCATED_COLOR,
        });
      }
    }
    if (total <= 0 || !segments.length) return { ...empty, total: 0 };
    // Arcs proportionnels, séparés par un fin liseré blanc.
    const gap = segments.length > 1 ? .6 : 0;
    let cursor = 0;
    const stops = segments.map((segment) => {
      const from = cursor;
      cursor += segment.value / total * 100;
      const to = Math.max(from, cursor - gap);
      return `${segment.color} ${from.toFixed(2)}% ${to.toFixed(2)}%, #fff ${to.toFixed(2)}% ${cursor.toFixed(2)}%`;
    });
    return { total, unit: empty.unit, segments, background: `conic-gradient(${stops.join(', ')})` };
  });

  /* ----- Évolution (quantité cumulée) ----- */
  readonly chartTicks = [1, .75, .5, .25, 0];
  readonly evolution = computed(() => {
    let cumulative = 0;
    return (this.data()?.evolution ?? []).map((period) => {
      cumulative += period.collectedKg;
      return { period, cumulative };
    });
  });
  readonly evolutionTotal = computed(() => this.evolution().at(-1)?.cumulative ?? 0);
  readonly chartMax = computed(() => this.niceMax(this.evolutionTotal()));
  readonly chart = computed(() => {
    const points = this.evolution();
    const width = 700;
    const top = 10;
    const bottom = 190;
    const max = this.chartMax();
    const step = points.length > 1 ? width / (points.length - 1) : 0;
    const coords = points.map((point, index) => ({
      x: points.length > 1 ? index * step : width / 2,
      y: bottom - point.cumulative / max * (bottom - top),
      ...point,
    }));
    const line = coords.map((point, index) => `${index ? 'L' : 'M'} ${point.x.toFixed(1)} ${point.y.toFixed(1)}`).join(' ');
    const area = coords.length ? `${line} L ${coords.at(-1)!.x.toFixed(1)} ${bottom} L ${coords[0].x.toFixed(1)} ${bottom} Z` : '';
    const labelEvery = Math.max(1, Math.ceil(coords.length / 8));
    return { coords, line, area, labelEvery, step };
  });
  readonly hovered = computed(() => {
    const index = this.hoverIndex();
    return index === null ? null : this.chart().coords[index] ?? null;
  });

  /* ----- Dernières opérations ----- */
  readonly operations = computed(() => {
    const all = this.data()?.recentOperations ?? [];
    return this.showAllOperations() ? all : all.slice(0, RECENT_PREVIEW);
  });
  readonly hasMoreOperations = computed(() => (this.data()?.recentOperations.length ?? 0) > RECENT_PREVIEW);

  constructor() {
    // Les marqueurs Leaflet suivent les groupes calculés ; le rendu lui-même n'est pas suivi.
    effect(() => {
      const groups = this.markerGroups();
      untracked(() => this.renderMarkers(groups));
    });
  }

  ngOnInit(): void {
    this.load();
    this.refreshTimer = setInterval(() => {
      if (document.visibilityState === 'visible' && !this.loading()) this.load(true);
    }, REFRESH_MS);
  }

  ngAfterViewInit(): void {
    const map = L.map(this.mapElement.nativeElement, { scrollWheelZoom: false, zoomControl: false, maxZoom: 19 })
      .setView(WAITING_CENTER, WAITING_ZOOM);
    this.map = map;

    // Imagerie aérienne Esri World Imagery (sans clé, attribution obligatoire), éclaircie en CSS ;
    // plan OpenStreetMap et noms de lieux Esri en option.
    this.baseLayers = {
      SATELLITE: L.tileLayer('https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}', {
        maxZoom: 19,
        maxNativeZoom: 18,
        className: 'cs-tiles-satellite',
        attribution: 'Imagerie &copy; Esri, Maxar, Earthstar Geographics et la communauté des utilisateurs SIG',
      }),
      PLAN: L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
        maxZoom: 19,
        className: 'cs-tiles-plan',
        attribution: '&copy; contributeurs OpenStreetMap',
      }),
    };
    this.labelsLayer = L.tileLayer('https://server.arcgisonline.com/ArcGIS/rest/services/Reference/World_Boundaries_and_Places/MapServer/tile/{z}/{y}/{x}', {
      maxZoom: 19,
      maxNativeZoom: 18,
      className: 'cs-tiles-labels',
      attribution: 'Noms de lieux &copy; Esri',
    });
    this.baseLayers.SATELLITE.addTo(map);

    this.layerControl().addTo(map);
    L.control.zoom({ position: 'bottomright', zoomInTitle: translate('supervision.zoomIn'), zoomOutTitle: translate('supervision.zoomOut') }).addTo(map);
    this.recenterControl().addTo(map);
    this.markerLayer = L.layerGroup().addTo(map);

    // La carte doit connaître sa taille réelle (grille, sidebar repliée…) pour bien cadrer.
    if (typeof ResizeObserver !== 'undefined') {
      this.resizeObserver = new ResizeObserver(() => map.invalidateSize({ pan: false }));
      this.resizeObserver.observe(this.mapElement.nativeElement);
    }
    this.renderMarkers(this.markerGroups());
  }

  ngOnDestroy(): void {
    if (this.refreshTimer) clearInterval(this.refreshTimer);
    this.resizeObserver?.disconnect();
    this.map?.remove();
    this.map = undefined;
  }

  /** `silent` : actualisation périodique, sans indicateur de chargement ni recadrage de la carte. */
  load(silent = false): void {
    const id = ++this.requestId;
    if (!silent) {
      this.loading.set(true);
      this.error.set('');
    }
    this.api.load(this.days()).subscribe({
      next: (data) => {
        if (id !== this.requestId) return;
        this.data.set(this.normalize(data));
        this.loading.set(false);
        this.error.set('');
        this.hoverIndex.set(null);
      },
      error: (error: HttpErrorResponse) => {
        if (id !== this.requestId) return;
        this.loading.set(false);
        if (silent && this.data()) return;
        this.data.set(null);
        this.error.set(error.status === 0
          ? 'common.errors.unreachable'
          : error.error?.error ?? 'supervision.errLoad');
      },
    });
  }

  setDays(value: number): void {
    if (value === this.days()) return;
    this.days.set(value);
    this.fitPending = true;
    this.showAllOperations.set(false);
    this.load();
  }

  setDistributionView(value: DistributionView): void {
    this.distributionView.set(value);
  }

  setMapFilter(filter: MapFilter): void {
    if (filter === this.mapFilter()) return;
    this.map?.closePopup();
    this.fitPending = true;
    this.mapFilter.set(filter);
  }

  /** Légende : même logique que la barre de filtres ; un second clic revient à « Toutes ». */
  toggleLegend(status: CollectionStatus): void {
    this.setMapFilter(this.mapFilter() === status ? 'ALL' : status);
  }

  /** Recadre sur les collectes visibles avec le filtre actif. */
  recenter(): void {
    if (!this.map) return;
    this.map.closePopup();
    this.fitTo(this.markerGroups());
  }

  setBaseLayer(layer: BaseLayer): void {
    if (!this.map || !this.baseLayers || layer === this.baseLayer()) return;
    this.map.removeLayer(this.baseLayers[this.baseLayer()]);
    this.baseLayers[layer].addTo(this.map);
    this.baseLayers[layer].bringToBack();
    this.baseLayer.set(layer);
    this.syncLayerButtons();
  }

  toggleLabels(): void {
    if (!this.map || !this.labelsLayer) return;
    if (this.map.hasLayer(this.labelsLayer)) this.map.removeLayer(this.labelsLayer); else this.labelsLayer.addTo(this.map);
    this.syncLayerButtons();
  }

  hoverAt(event: MouseEvent, plot: HTMLElement): void {
    const coords = this.chart().coords;
    if (!coords.length) return;
    const rect = plot.getBoundingClientRect();
    const x = (event.clientX - rect.left) / rect.width * 700;
    const index = this.chart().step ? Math.round(x / this.chart().step) : 0;
    this.hoverIndex.set(Math.min(Math.max(index, 0), coords.length - 1));
  }

  /* ----- Formatage ----- */

  kg(value: number | null | undefined): string {
    return value === null || value === undefined ? '—'
      : new Intl.NumberFormat(locale(), { maximumFractionDigits: value < 100 ? 1 : 0 }).format(value);
  }

  duration(minutes: number | null): string {
    if (minutes === null) return '—';
    const total = Math.round(minutes);
    if (total < 60) return `${total} min`;
    const hours = Math.floor(total / 60);
    const rest = total % 60;
    return rest ? `${hours} h ${rest.toString().padStart(2, '0')} min` : `${hours} h`;
  }

  axisLabel(value: number): string {
    return new Intl.NumberFormat(locale(), { notation: value >= 100000 ? 'compact' : 'standard', maximumFractionDigits: 1 }).format(value);
  }

  evolutionLabel(period: CollectionPeriod, short = false): string {
    const start = this.parseDay(period.start);
    const day = new Intl.DateTimeFormat(locale(), { day: 'numeric', month: 'short' }).format(start);
    if (this.data()?.granularity !== 'WEEK' || short) return day;
    const last = this.parseDay(period.end);
    last.setDate(last.getDate() - 1);
    return `${day} – ${new Intl.DateTimeFormat(locale(), { day: 'numeric', month: 'short' }).format(last)}`;
  }

  statusLabel(status: TourStatus | string | null): string {
    return enumLabel('tourStatus', status);
  }

  legendLabel(status: CollectionStatus): string {
    return { COMPLETED: translate('supervision.legend.done'), IN_PROGRESS: translate('supervision.legend.ongoing'), PLANNED: translate('supervision.legend.planned') }[status];
  }

  filterCount(filter: MapFilter): number {
    return filter === 'ALL' ? this.locatedPoints().length : this.statusCounts()[filter];
  }

  reference(tourId: string): string {
    return `TRN-${tourId.slice(0, 8).toUpperCase()}`;
  }

  operationTitle(operation: CollectionOperation): string {
    const verb = this.legendLabel(operation.status === 'COMPLETED' ? 'COMPLETED' : operation.status === 'IN_PROGRESS' ? 'IN_PROGRESS' : 'PLANNED');
    const names = operation.orchardNames;
    const place = names.length > 2 ? `${names.slice(0, 2).join(', ')} +${names.length - 2}` : names.join(', ');
    return place ? `${verb} — ${place}` : verb;
  }

  /** Planifiée : date prévue ; sinon temps écoulé depuis la dernière mise à jour. */
  operationTime(operation: CollectionOperation): string {
    if (operation.status === 'PLANNED' && operation.scheduledDate) return this.plannedDay(operation.scheduledDate);
    return this.relativeTime(operation.occurredAt);
  }

  relativeTime(date: string | null): string {
    if (!date) return '—';
    const minutes = Math.round((Date.now() - new Date(date).getTime()) / 60000);
    if (minutes < 0) return this.plannedDay(date);
    if (minutes < 1) return translate('common.justNow');
    if (minutes < 60) return translate('common.minutesAgo', { count: minutes });
    const hours = Math.round(minutes / 60);
    if (hours < 24) return translate('common.hoursAgo', { count: hours });
    const days = Math.round(hours / 24);
    if (days < 30) return translate('common.daysAgo', { count: days });
    return new Intl.DateTimeFormat(locale(), { day: '2-digit', month: '2-digit', year: 'numeric' }).format(new Date(date));
  }

  /* ----- Carte : rendu Leaflet ----- */

  /** Réponse API sécurisée : statuts connus uniquement, listes toujours présentes (backend plus ancien). */
  private normalize(data: CollectionSupervision): CollectionSupervision {
    return {
      ...data,
      points: (data.points ?? [])
        .filter((point) => STATUSES.includes(point.status))
        .map((point) => ({ ...point, vehicles: Array.isArray(point.vehicles) ? point.vehicles : [] })),
      recentOperations: data.recentOperations ?? [],
      evolution: data.evolution ?? [],
    };
  }

  private groupMarkers(points: CollectionPoint[]): MarkerGroup[] {
    const groups = new Map<string, MarkerGroup>();
    for (const point of points) {
      const place = `${point.latitude!.toFixed(5)},${point.longitude!.toFixed(5)}`;
      const key = `${place}|${point.status}`;
      const group = groups.get(key);
      if (group) group.points.push(point);
      else groups.set(key, { key, lat: point.latitude!, lng: point.longitude!, status: point.status, points: [point], offsetX: 0 });
    }
    // Statuts différents au même endroit : pictogrammes côte à côte (décalage écran uniquement).
    const byPlace = new Map<string, MarkerGroup[]>();
    groups.forEach((group) => {
      const place = group.key.split('|')[0];
      byPlace.set(place, [...(byPlace.get(place) ?? []), group]);
    });
    byPlace.forEach((siblings) => {
      siblings.sort((a, b) => STATUSES.indexOf(a.status) - STATUSES.indexOf(b.status));
      siblings.forEach((group, index) => { group.offsetX = (index - (siblings.length - 1) / 2) * MARKER_SPACING; });
    });
    return [...groups.values()];
  }

  private renderMarkers(groups: MarkerGroup[]): void {
    if (!this.map || !this.markerLayer) return;
    // Actualisation sans changement : on garde les marqueurs (et l'infobulle ouverte).
    const signature = groups.map((group) => group.key + ':' + group.points
      .map((p) => `${p.tourId}|${p.requestId}|${p.collectedKg}|${p.estimatedKg}`).join(',')).join(';');
    if (signature === this.markersSignature && !this.fitPending) return;
    this.markersSignature = signature;
    this.markerLayer.clearLayers();
    for (const group of groups) {
      try {
        this.createMarker(group).addTo(this.markerLayer);
      } catch (error) {
        // Une donnée inattendue ne doit pas empêcher l'affichage des autres collectes.
        console.warn('Marqueur de collecte ignoré', group.key, error);
      }
    }
    if (!this.fitPending || !this.data()) return;
    this.fitPending = false;
    this.fitTo(groups);
  }

  private createMarker(group: MarkerGroup): L.Marker {
    const name = group.points[0].orchardName ?? translate('stats.unnamedOrchard');
    const count = group.points.length;
    const label = `${name} — ${this.legendLabel(group.status)}${count > 1 ? ' ' + translate('supervision.countParen', { count }) : ''}`;
    const pin = document.createElement('span');
    pin.className = 'cs-marker';
    pin.dataset['status'] = group.status;
    pin.append(lucideSvg(STATUS_LUCIDE[group.status], 19, group.status === 'COMPLETED' ? 3 : 2.2));
    if (count > 1) {
      const badge = document.createElement('b');
      badge.textContent = String(count);
      pin.append(badge);
    }
    const half = MARKER_SIZE / 2;
    const icon = L.divIcon({
      className: 'cs-marker-icon',
      html: pin,
      iconSize: [MARKER_SIZE, MARKER_SIZE],
      iconAnchor: [half - group.offsetX, half],
      popupAnchor: [group.offsetX, -half - 2],
    });
    return L.marker([group.lat, group.lng], {
      icon,
      title: label,
      alt: label,
      keyboard: true,
      riseOnHover: true,
      zIndexOffset: group.status === 'IN_PROGRESS' ? 1000 : group.status === 'PLANNED' ? 500 : 0,
    }).bindPopup(() => this.popup(group), {
      className: 'cs-popup-wrapper', minWidth: 250, maxWidth: 300, autoPanPadding: [28, 28],
    });
  }

  private fitTo(groups: MarkerGroup[]): void {
    if (!this.map) return;
    this.map.invalidateSize({ pan: false });
    if (groups.length === 1) {
      this.map.setView([groups[0].lat, groups[0].lng], SINGLE_ZOOM);
    } else if (groups.length > 1) {
      const bounds = L.latLngBounds(groups.map((group) => [group.lat, group.lng] as L.LatLngTuple));
      // Collectes au même endroit : bornes nulles, on centre comme pour une collecte isolée.
      if (bounds.getNorthEast().equals(bounds.getSouthWest())) this.map.setView(bounds.getCenter(), SINGLE_ZOOM);
      else this.map.fitBounds(bounds, { paddingTopLeft: [56, 56], paddingBottomRight: [64, 56], maxZoom: FIT_MAX_ZOOM });
    }
    // Aucun marqueur : la vue reste en place, l'état vide est affiché par-dessus.
  }

  /** Sélecteur de fond : Satellite / Plan, et noms de lieux en surimpression. */
  private layerControl(): L.Control {
    const control = new L.Control({ position: 'topright' });
    control.onAdd = () => {
      const bar = L.DomUtil.create('div', 'cs-layers');
      bar.setAttribute('role', 'group');
      bar.setAttribute('aria-label', translate('supervision.baseLayer'));
      const make = (text: string, onClick: () => void): HTMLButtonElement => {
        const button = L.DomUtil.create('button', '', bar) as HTMLButtonElement;
        button.type = 'button';
        button.textContent = text;
        L.DomEvent.on(button, 'click', (event) => { L.DomEvent.stop(event); onClick(); });
        return button;
      };
      this.layerButtons.base.SATELLITE = make('Satellite', () => this.setBaseLayer('SATELLITE'));
      this.layerButtons.base.PLAN = make('Plan', () => this.setBaseLayer('PLAN'));
      L.DomUtil.create('span', 'cs-layers-sep', bar);
      this.layerButtons.labels = make('Noms', () => this.toggleLabels());
      this.layerButtons.labels.title = translate('supervision.showLabels');
      L.DomEvent.disableClickPropagation(bar);
      L.DomEvent.disableScrollPropagation(bar);
      this.syncLayerButtons();
      return bar;
    };
    return control;
  }

  private syncLayerButtons(): void {
    (Object.keys(this.layerButtons.base) as BaseLayer[]).forEach((layer) => {
      const button = this.layerButtons.base[layer]!;
      button.classList.toggle('on', layer === this.baseLayer());
      button.setAttribute('aria-pressed', String(layer === this.baseLayer()));
    });
    const labelsOn = !!this.map && !!this.labelsLayer && this.map.hasLayer(this.labelsLayer);
    this.layerButtons.labels?.classList.toggle('on', labelsOn);
    this.layerButtons.labels?.setAttribute('aria-pressed', String(labelsOn));
  }

  /** Bouton « Recentrer » sous les contrôles de zoom. */
  private recenterControl(): L.Control {
    const control = new L.Control({ position: 'bottomright' });
    control.onAdd = () => {
      const bar = L.DomUtil.create('div', 'leaflet-bar cs-recenter');
      const button = L.DomUtil.create('a', '', bar);
      button.href = '#';
      button.title = translate('supervision.recenter');
      button.setAttribute('role', 'button');
      button.setAttribute('aria-label', translate('supervision.recenter'));
      button.append(lucideSvg(MapPin, 18, 2));
      L.DomEvent.disableClickPropagation(bar);
      L.DomEvent.on(button, 'click', (event) => {
        L.DomEvent.preventDefault(event);
        this.recenter();
      });
      return bar;
    };
    return control;
  }

  /** Popup construite en DOM (textContent) : aucune donnée injectée en HTML ; lignes absentes si la donnée manque. */
  private popup(group: MarkerGroup): HTMLElement {
    const first = group.points[0];
    const root = this.el('div', 'cs-popup');

    const head = this.el('div', 'cs-popup-head');
    const icon = this.el('span', 'cs-popup-icon');
    icon.dataset['status'] = group.status;
    icon.append(lucideSvg(STATUS_LUCIDE[group.status], 18, 2.2));
    const titles = this.el('div', 'cs-popup-titles');
    titles.append(this.el('small', '', translate('map.orchard')), this.el('strong', '', first.orchardName ?? translate('stats.unnamedOrchard')));
    const place = [first.farmerName, first.region].filter((value): value is string => !!value).join(' · ');
    if (place) titles.append(this.el('span', 'cs-popup-sub', place));
    head.append(icon, titles);
    root.append(head);

    const sorted = [...group.points].sort((a, b) => (b.scheduledDate ?? '').localeCompare(a.scheduledDate ?? ''));
    for (const point of sorted.slice(0, POPUP_MAX_ITEMS)) root.append(this.popupItem(point));
    if (sorted.length > POPUP_MAX_ITEMS) {
      root.append(this.el('p', 'cs-popup-more', translate('supervision.popupMore', { count: sorted.length - POPUP_MAX_ITEMS })));
    }
    return root;
  }

  private popupItem(point: CollectionPoint): HTMLElement {
    const item = this.el('section', 'cs-popup-item');
    const top = this.el('div', 'cs-popup-top');
    top.append(this.el('span', 'cs-popup-ref', this.reference(point.tourId)));
    const badge = this.el('span', 'cs-popup-badge', this.statusLabel(point.status));
    badge.dataset['status'] = point.status;
    top.append(badge);
    item.append(top);

    // Quantité mise en évidence : récoltée si saisie, sinon prévue.
    if (point.collectedKg !== null || point.estimatedKg !== null) {
      const qty = this.el('div', 'cs-popup-qty');
      qty.append(lucideSvg(Scale, 18, 2));
      const text = this.el('div');
      if (point.collectedKg !== null) {
        text.append(this.el('strong', '', `${this.kg(point.collectedKg)} kg`), this.el('span', '', translate('supervision.harvestedWord')));
        if (point.estimatedKg !== null) text.append(this.el('small', '', translate('supervision.ofPlanned', { kg: this.kg(point.estimatedKg) })));
      } else {
        text.append(this.el('strong', '', `${this.kg(point.estimatedKg)} kg`), this.el('span', '', translate('supervision.plannedWord')));
      }
      qty.append(text);
      item.append(qty);
    }

    const date = point.scheduledDate ? new Date(point.scheduledDate) : null;
    const vehicles = point.vehicles.map((v) => `${v.category === 'TRACTOR' ? translate('supervision.tractor') : translate('supervision.benne')} ${v.name}`).join(', ');
    const rows: [LucideIconData, string, string | null][] = [
      [Calendar, translate('common.date'), date ? new Intl.DateTimeFormat(locale(), { weekday: 'short', day: 'numeric', month: 'long', year: 'numeric' }).format(date) : null],
      [Clock, point.status === 'PLANNED' ? translate('supervision.plannedTime') : translate('supervision.time'), date ? new Intl.DateTimeFormat(locale(), { hour: '2-digit', minute: '2-digit' }).format(date) : null],
      [Truck, 'Véhicules', vehicles || null],
      [MapPin, 'Destination', point.pressoirName],
      [User, translate('supervision.lead'), point.teamLeaderName ? translate('supervision.teamLeaderOf', { name: point.teamLeaderName }) : null],
    ];
    const list = this.el('ul', 'cs-popup-rows');
    for (const [rowIcon, label, value] of rows) {
      if (!value) continue;
      const li = this.el('li');
      li.append(lucideSvg(rowIcon, 14, 2), this.el('span', '', label), this.el('strong', '', value));
      list.append(li);
    }
    item.append(list);
    return item;
  }

  private el<K extends keyof HTMLElementTagNameMap>(tag: K, className = '', text?: string): HTMLElementTagNameMap[K] {
    const element = document.createElement(tag);
    if (className) element.className = className;
    if (text !== undefined) element.textContent = text;
    return element;
  }

  /* ----- Utilitaires ----- */

  private topShares(shares: CollectionShare[], total: number, fallback: string, othersNoun: string): DonutSegment[] {
    const segments: DonutSegment[] = shares.slice(0, MAX_SHARES).map((share, index) => ({
      key: share.key, label: share.label ?? fallback, value: share.value, percent: share.percent, color: SHARE_COLORS[index],
    }));
    const others = shares.slice(MAX_SHARES);
    if (others.length) {
      const value = others.reduce((sum, share) => sum + share.value, 0);
      segments.push({ key: 'others', label: translate('supervision.others', { noun: othersNoun, count: others.length }), value, percent: this.percent(value, total), color: OTHERS_COLOR });
    }
    return segments;
  }

  private plannedDay(date: string): string {
    const target = new Date(date);
    const today = new Date();
    const diff = Math.round((new Date(target.getFullYear(), target.getMonth(), target.getDate()).getTime()
      - new Date(today.getFullYear(), today.getMonth(), today.getDate()).getTime()) / 86400000);
    if (diff === 0) return 'Aujourd’hui';
    if (diff === 1) return 'Demain';
    const formatted = new Intl.DateTimeFormat(locale(), { day: '2-digit', month: '2-digit', year: 'numeric' }).format(target);
    return diff > 1 ? translate('monitoring.plannedOn', { date: formatted }) : translate('supervision.plannedNotStarted', { date: formatted });
  }

  private trend(current: number, previous: number | null): number | null {
    return previous && previous > 0 ? Math.round((current - previous) / previous * 100) : null;
  }

  private percent(value: number, total: number): number {
    return total > 0 ? Math.round(value / total * 1000) / 10 : 0;
  }

  private niceMax(value: number): number {
    if (value <= 0) return 1000;
    const step = Math.pow(10, Math.floor(Math.log10(value)));
    for (const factor of [1, 1.2, 1.5, 2, 2.5, 3, 4, 5, 6, 8, 10]) {
      if (factor * step >= value * 1.05) return factor * step;
    }
    return 10 * step;
  }

  private parseDay(value: string): Date {
    const [year, month, day] = value.split('-').map(Number);
    return new Date(year, month - 1, day);
  }
}
