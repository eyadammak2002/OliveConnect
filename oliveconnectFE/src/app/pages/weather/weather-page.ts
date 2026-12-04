import { TranslatePipe, LocaleNumberPipe, LocaleDatePipe } from '../../i18n/i18n.pipes';
import { Component, ElementRef, OnDestroy, OnInit, ViewChild, computed, effect, inject, signal, untracked } from '@angular/core';
import { hasKey, lang, locale, translate } from '../../i18n/i18n.service';
import { RouterLink } from '@angular/router';
import * as L from 'leaflet';
import { CloudRain, CloudSun, Droplets, Thermometer, TriangleAlert, Wind } from 'lucide-angular';
import { OC_MAP_COLORS, OC_POPUP_OPTIONS, createOliveMap, ocMarkerIcon, ocPopup } from '../../components/olive-map/olive-map';
import { Orchard } from '../../models/orchard.model';
import { OrchardWeather, WeatherBundle } from '../../models/weather.model';
import { AuthService } from '../../services/auth.service';
import { OrchardService } from '../../services/orchard.service';
import { WeatherService } from '../../services/weather.service';

@Component({
  selector: 'app-weather-page',
  imports: [TranslatePipe, LocaleNumberPipe, LocaleDatePipe, RouterLink],
  templateUrl: './weather-page.html',
  styleUrl: './weather-page.css',
})
export class WeatherPage implements OnInit, OnDestroy {
  /**
   * La carte est dans le bloc @if (weather()) : elle n'existe pas tant que la météo n'est pas chargée
   * (ou si le service météo répond une erreur). On crée donc la carte Leaflet quand l'élément
   * apparaît, et on la détruit quand il disparaît, au lieu de supposer qu'il existe dès le départ.
   */
  @ViewChild('mapElement')
  private set mapElement(ref: ElementRef<HTMLDivElement> | undefined) {
    if (ref && !this.map) {
      this.initMap(ref.nativeElement);
    } else if (!ref && this.map) {
      this.map.remove();
      this.map = undefined;
      this.markers = undefined;
      this.markerById.clear();
    }
  }

  private readonly orchardService = inject(OrchardService);
  private readonly weatherService = inject(WeatherService);
  private readonly authService = inject(AuthService);
  private map?: L.Map;
  private markers?: L.LayerGroup;
  private readonly markerById = new Map<string, L.Marker>();
  readonly mapColors = { normal: OC_MAP_COLORS.green, alert: OC_MAP_COLORS.orange };

  readonly orchards = signal<Orchard[]>([]);
  readonly locatedOrchards = computed(() => this.orchards().filter((orchard) =>
    orchard.latitude !== null && orchard.longitude !== null));
  readonly selectedOrchardId = signal('');
  readonly weather = signal<WeatherBundle | null>(null);
  readonly mapOrchards = signal<OrchardWeather[]>([]);
  readonly loading = signal(true);
  readonly refreshing = signal(false);
  readonly error = signal<string | null>(null);
  readonly mapError = signal<string | null>(null);
  readonly selectedOrchard = computed(() =>
    this.orchards().find((orchard) => orchard.id === this.selectedOrchardId()) ?? null);
  readonly highTemperaturePath = computed(() => this.svgPath(
    this.weather()?.daily.map((day) => day.maxTemperature) ?? []));
  readonly lowTemperaturePath = computed(() => this.svgPath(
    this.weather()?.daily.map((day) => day.minTemperature) ?? []));
  readonly humidityPath = computed(() => this.svgPath(
    this.weather()?.daily.map((day) => day.humidity) ?? []));
  readonly rainfallBars = computed(() => {
    const daily = this.weather()?.daily ?? [];
    const maximum = Math.max(...daily.map((day) => day.precipitation), 1);
    return daily.map((day) => ({
      ...day,
      barHeight: Math.max(day.precipitation === 0 ? 3 : day.precipitation / maximum * 100, 3),
    }));
  });


  constructor() {
    // Textes météo (conditions, alertes, conseils) produits par le serveur dans la langue demandée :
    // rechargés sans indicateur de chargement quand la langue change.
    let current = lang();
    effect(() => {
      const next = lang();
      if (next !== current) { current = next; untracked(() => this.reloadForLanguage()); }
    });
  }

  ngOnInit(): void {
    this.orchardService.findMine().subscribe({
      next: (orchards) => {
        this.orchards.set(orchards);
        const firstLocated = orchards.find((orchard) => orchard.latitude !== null && orchard.longitude !== null);
        if (firstLocated) {
          this.selectedOrchardId.set(firstLocated.id);
          this.loadWeather(firstLocated.id);
        } else {
          this.loading.set(false);
        }
        const farmerId = this.authService.currentUser()?.id;
        if (farmerId) {
          this.weatherService.map(farmerId).subscribe({
            next: (items) => {
              this.mapOrchards.set(items);
              this.renderMarkers();
            },
            error: () => this.mapError.set('weather.mapErr'),
          });
        }
      },
      error: () => {
        this.error.set('weather.orchardsErr');
        this.loading.set(false);
      },
    });
  }

  private initMap(element: HTMLDivElement): void {
    this.map = createOliveMap(element, {
      center: [34.7406, 10.7603],
      zoom: 8,
      recenter: { title: () => translate('weather.recenter'), onClick: () => this.fitToMarkers() },
    });
    this.markers = L.layerGroup().addTo(this.map);
    this.renderMarkers();
  }

  ngOnDestroy(): void {
    this.map?.remove();
  }

  selectOrchard(event: Event): void {
    const orchardId = (event.target as HTMLSelectElement).value;
    this.selectedOrchardId.set(orchardId);
    const marker = this.markerById.get(orchardId);
    if (this.map && marker) {
      this.map.flyTo(marker.getLatLng(), Math.max(this.map.getZoom(), 15), { duration: 0.6 });
      marker.openPopup();
    }
    this.weather.set(null);
    this.loadWeather(orchardId);
  }

  refresh(): void {
    const orchardId = this.selectedOrchardId();
    if (!orchardId) return;
    this.refreshing.set(true);
    this.error.set(null);
    this.weatherService.refresh(orchardId).subscribe({
      next: (weather) => {
        this.weather.set(weather);
        this.refreshing.set(false);
      },
      error: () => {
        this.error.set('weather.refreshErr');
        this.refreshing.set(false);
      },
    });
  }

  weatherIcon(code: number): string {
    if (code === 0 || code === 1) return '☀';
    if (code === 2 || code === 3) return '☁';
    if (code >= 51 && code <= 67 || code >= 80 && code <= 82) return '☂';
    if (code >= 95) return 'ϟ';
    if (code === 45 || code === 48) return '≋';
    return '◌';
  }

  alertLabel(type: string): string {
    return hasKey('weather.alert.' + type) ? translate('weather.alert.' + type) : type;
  }

  priorityLabel(priority: string): string {
    return hasKey('weather.priority.' + priority) ? translate('weather.priority.' + priority) : priority;
  }

  dateLabel(value: string): string {
    return new Intl.DateTimeFormat(locale(), { weekday: 'short', day: 'numeric', month: 'short' })
      .format(new Date(`${value}T12:00:00`));
  }

  hourLabel(value: string): string {
    return new Intl.DateTimeFormat(locale(), { hour: '2-digit', minute: '2-digit' })
      .format(new Date(value));
  }

  private reloadForLanguage(): void {
    const orchardId = this.selectedOrchardId();
    if (orchardId && this.weather()) {
      this.weatherService.current(orchardId).subscribe({ next: (weather) => this.weather.set(weather), error: () => undefined });
    }
    const farmerId = this.authService.currentUser()?.id;
    if (farmerId && this.mapOrchards().length) {
      this.weatherService.map(farmerId).subscribe({
        next: (items) => {
          this.mapOrchards.set(items);
          this.renderMarkers();
        },
        error: () => undefined,
      });
    }
  }

  loadWeather(orchardId: string): void {
    if (!orchardId) {
      this.weather.set(null);
      this.loading.set(false);
      return;
    }
    this.loading.set(true);
    this.error.set(null);
    this.weatherService.current(orchardId).subscribe({
      next: (weather) => {
        this.weather.set(weather);
        this.loading.set(false);
      },
      error: (response: { status?: number }) => {
        this.error.set(response.status === 422
          ? 'weather.noGps'
          : response.status === 0
            ? 'common.errors.unreachable'
            : 'weather.unavailable');
        this.loading.set(false);
      },
    });
  }

  private svgPath(values: number[]): string {
    if (!values.length) return '';
    const min = Math.min(...values);
    const max = Math.max(...values);
    const range = Math.max(max - min, 1);
    const width = 680;
    return values.map((value, index) => {
      const x = values.length === 1 ? width / 2 : 10 + index * (width - 20) / (values.length - 1);
      const y = 150 - ((value - min) / range) * 112;
      return `${index === 0 ? 'M' : 'L'}${x.toFixed(1)} ${y.toFixed(1)}`;
    }).join(' ');
  }

  private renderMarkers(): void {
    if (!this.map || !this.markers) return;
    this.markers.clearLayers();
    this.markerById.clear();
    for (const orchard of this.mapOrchards()) {
      const highAlerts = orchard.alerts.filter((alert) => alert.severity === 'high' || alert.severity === 'critical');
      const color = highAlerts.length ? this.mapColors.alert : this.mapColors.normal;
      const icon = highAlerts.length ? TriangleAlert : CloudSun;
      const marker = L.marker([orchard.latitude, orchard.longitude], {
        icon: ocMarkerIcon({ color, icon, size: 32 }),
        title: orchard.orchardName,
        alt: orchard.orchardName,
        riseOnHover: true,
      });
      const current = orchard.current;
      marker.bindPopup(() => ocPopup({
        kicker: translate('map.orchard'),
        title: orchard.orchardName,
        subtitle: orchard.location || undefined,
        color,
        icon,
        highlight: { icon: Thermometer, value: `${Math.round(current.temperature)}°`, label: current.condition },
        rows: [
          { icon: Droplets, label: translate('weather.humidity'), value: `${Math.round(current.humidity)} %` },
          { icon: Wind, label: translate('weather.wind'), value: `${Math.round(current.windSpeed)} km/h` },
          { icon: CloudRain, label: translate('weather.rainRisk'), value: `${Math.round(current.precipitationProbability)} %` },
        ],
        footer: highAlerts.length ? highAlerts.map((alert) => this.alertLabel(alert.type)).join(' · ') : undefined,
      }), OC_POPUP_OPTIONS).addTo(this.markers);
      this.markerById.set(orchard.orchardId, marker);
    }
    this.fitToMarkers();
  }

  private fitToMarkers(): void {
    if (!this.map) return;
    const located = this.mapOrchards();
    if (located.length === 1) {
      this.map.setView([located[0].latitude, located[0].longitude], 14);
    } else if (located.length > 1) {
      this.map.fitBounds(L.latLngBounds(located.map((orchard) =>
        [orchard.latitude, orchard.longitude] as L.LatLngTuple)), { padding: [36, 36], maxZoom: 14 });
    }
  }
}
