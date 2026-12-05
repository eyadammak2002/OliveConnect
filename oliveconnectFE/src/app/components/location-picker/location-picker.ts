import { AfterViewInit, Component, ElementRef, OnDestroy, effect, input, output, viewChild } from '@angular/core';
import * as L from 'leaflet';
import { translate } from '../../i18n/i18n.service';
import { TranslatePipe } from '../../i18n/i18n.pipes';
import { MapPin } from 'lucide-angular';
import { OC_MAP_COLORS, createOliveMap, ocMarkerIcon } from '../olive-map/olive-map';

const TUNISIA_CENTER: L.LatLngTuple = [34.0, 9.5];
const TUNISIA_ZOOM = 6;

@Component({
  selector: 'app-location-picker',
  imports: [TranslatePipe],
  template: `<div #mapHost class="location-map" role="application" [attr.aria-label]="'map.pickerAria' | t"></div>`,
  styles: `
    :host { display: block; }
    .location-map { height: 280px; }
  `,
})
export class LocationPicker implements AfterViewInit, OnDestroy {
  readonly latitude = input<number | null>(null);
  readonly longitude = input<number | null>(null);
  readonly positionChange = output<{ latitude: number; longitude: number }>();

  private readonly mapHost = viewChild.required<ElementRef<HTMLDivElement>>('mapHost');
  private map?: L.Map;
  private marker?: L.Marker;

  constructor() {
    effect(() => {
      const lat = this.latitude();
      const lng = this.longitude();
      if (this.map) this.sync(lat, lng);
    });
  }

  ngAfterViewInit(): void {
    // Molette conservée (comportement d'origine du sélecteur) ; satellite utile pour repérer la parcelle.
    this.map = createOliveMap(this.mapHost().nativeElement, {
      center: TUNISIA_CENTER,
      zoom: TUNISIA_ZOOM,
      scrollWheelZoom: true,
      recenter: { title: () => translate('map.pickerRecenter'), onClick: () => this.recenter() },
    });
    this.map.on('click', (event: L.LeafletMouseEvent) =>
      this.positionChange.emit({ latitude: event.latlng.lat, longitude: event.latlng.lng }));
    this.sync(this.latitude(), this.longitude());
    setTimeout(() => this.map?.invalidateSize());
  }

  ngOnDestroy(): void {
    this.map?.remove();
    this.map = undefined;
    this.marker = undefined;
  }

  /** Recentre sur le marqueur s'il existe, sinon sur la Tunisie. */
  private recenter(): void {
    if (!this.map) return;
    if (this.marker) this.map.setView(this.marker.getLatLng(), Math.max(this.map.getZoom(), 16));
    else this.map.setView(TUNISIA_CENTER, TUNISIA_ZOOM);
  }

  private sync(lat: number | null, lng: number | null): void {
    if (!this.map) return;
    if (lat === null || lng === null || !Number.isFinite(lat) || !Number.isFinite(lng)
      || lat < -90 || lat > 90 || lng < -180 || lng > 180) {
      this.marker?.remove();
      this.marker = undefined;
      return;
    }
    if (this.marker) {
      this.marker.setLatLng([lat, lng]);
    } else {
      this.marker = L.marker([lat, lng], {
        icon: ocMarkerIcon({ color: OC_MAP_COLORS.forest, icon: MapPin, size: 36 }),
        draggable: true,
        title: translate('map.pickerMarker'),
      }).addTo(this.map);
      this.marker.on('dragend', () => {
        const { lat: newLat, lng: newLng } = this.marker!.getLatLng();
        this.positionChange.emit({ latitude: newLat, longitude: newLng });
      });
    }
    // Ne recentre que si le point est hors de la vue (relevé GPS, saisie) ; un clic sur la carte ne la déplace pas.
    if (!this.map.getBounds().pad(-0.1).contains([lat, lng])) {
      this.map.setView([lat, lng], Math.max(this.map.getZoom(), 16));
    }
  }
}
