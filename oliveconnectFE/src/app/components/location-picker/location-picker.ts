import { AfterViewInit, Component, ElementRef, OnDestroy, effect, input, output, viewChild } from '@angular/core';
import * as L from 'leaflet';

const TUNISIA_CENTER: L.LatLngTuple = [34.0, 9.5];

// Icône SVG intégrée : évite les problèmes de chemins des images par défaut de Leaflet avec Angular.
const MARKER_ICON = L.icon({
  iconUrl: 'data:image/svg+xml;utf8,' + encodeURIComponent(
    '<svg xmlns="http://www.w3.org/2000/svg" width="32" height="42" viewBox="0 0 32 42">' +
    '<path d="M16 0C7.2 0 0 7 0 15.7 0 27 16 42 16 42s16-15 16-26.3C32 7 24.8 0 16 0z" fill="#2d4d38"/>' +
    '<circle cx="16" cy="15.5" r="6" fill="#fff"/></svg>'),
  iconSize: [32, 42],
  iconAnchor: [16, 42],
});

@Component({
  selector: 'app-location-picker',
  template: `<div #mapHost class="location-map" role="application" aria-label="Carte de l’emplacement du verger"></div>`,
  styles: `
    :host { display: block; }
    .location-map { height: 280px; border-radius: 12px; border: 1px solid #d5ded2; z-index: 0; }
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
    this.map = L.map(this.mapHost().nativeElement, { center: TUNISIA_CENTER, zoom: 6 });
    L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
      maxZoom: 19,
      attribution: '&copy; contributeurs <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>',
    }).addTo(this.map);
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
      this.marker = L.marker([lat, lng], { icon: MARKER_ICON, draggable: true }).addTo(this.map);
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
