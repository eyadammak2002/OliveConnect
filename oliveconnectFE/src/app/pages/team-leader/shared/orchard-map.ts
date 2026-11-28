import { AfterViewInit, ChangeDetectionStrategy, Component, ElementRef, OnDestroy, effect, input, viewChild } from '@angular/core';
import * as L from 'leaflet';
import { CollectionPoint, FieldOrchard, ORCHARD_STATUS_LABEL, STATUS_TONE, progressOf } from '../team-leader.model';

const COLORS: Record<string, string> = { grey: '#94a3b8', blue: '#2563eb', orange: '#f59e0b', green: '#16a34a', red: '#dc2626' };
const esc = (v: string | number): string =>
  String(v).replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[c]!);

/** Carte Leaflet / OpenStreetMap : vergers colorés selon l'avancement + points de collecte. */
@Component({
  selector: 'tl-orchard-map',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div #host class="tl-map" [class.tall]="tall()" role="application" aria-label="Carte des vergers"></div>
    <div class="map-legend">
      <span><i style="background:#94a3b8"></i>En attente</span>
      <span><i style="background:#2563eb"></i>En cours</span>
      <span><i style="background:#f59e0b"></i>Partiel</span>
      <span><i style="background:#16a34a"></i>Récolté</span>
      <span><i style="background:#dc2626"></i>Problème signalé</span>
      <span><i style="background:#7c3aed;border-radius:3px"></i>Point de collecte</span>
    </div>
    @if (missing() > 0) { <p style="font-size:12.5px;color:#5f6f62;margin-top:6px">{{ missing() }} verger(s) sans coordonnées GPS ne sont pas affichés.</p> }`,
})
export class OrchardMap implements AfterViewInit, OnDestroy {
  readonly orchards = input.required<FieldOrchard[]>();
  readonly points = input<CollectionPoint[]>([]);
  readonly tall = input(false);
  /** Verger à mettre en avant : la carte se centre dessus et ouvre sa bulle. */
  readonly focusId = input<string | null>(null);
  private readonly markers = new Map<string, L.Marker>();
  private readonly host = viewChild.required<ElementRef<HTMLDivElement>>('host');
  private map?: L.Map;
  private layer = L.layerGroup();

  protected missing = (): number => this.orchards().filter((o) => !this.hasCoords(o)).length;

  constructor() {
    effect(() => {
      const orchards = this.orchards();
      const points = this.points();
      if (this.map) this.draw(orchards, points);
    });
    effect(() => {
      const id = this.focusId();
      const marker = id ? this.markers.get(id) : undefined;
      if (!this.map || !marker) return;
      this.map.flyTo(marker.getLatLng(), Math.max(this.map.getZoom(), 15), { duration: 0.6 });
      marker.openPopup();
    });
  }

  ngAfterViewInit(): void {
    this.map = L.map(this.host().nativeElement, { scrollWheelZoom: false }).setView([34.74, 10.76], 9);
    L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
      maxZoom: 18, attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>',
    }).addTo(this.map);
    this.layer.addTo(this.map);
    this.draw(this.orchards(), this.points());
    setTimeout(() => this.map?.invalidateSize(), 150);
  }

  ngOnDestroy(): void {
    this.map?.remove();
  }

  private hasCoords(o: FieldOrchard): boolean {
    return Math.abs(o.lat) > 0.0001 && Math.abs(o.lng) > 0.0001;
  }

  private draw(orchards: FieldOrchard[], points: CollectionPoint[]): void {
    this.layer.clearLayers();
    this.markers.clear();
    const bounds: L.LatLngTuple[] = [];
    for (const o of orchards.filter((x) => this.hasCoords(x))) {
      const color = COLORS[STATUS_TONE[o.status]];
      const icon = L.divIcon({
        className: '', iconSize: [26, 26], iconAnchor: [13, 26], popupAnchor: [0, -24],
        html: `<div class="tl-pin" style="background:${color}"></div>`,
      });
      const marker = L.marker([o.lat, o.lng], { icon, title: o.name });
      marker
        .bindPopup(
          `<b>${esc(o.name)}</b><br>${esc(o.farmer)} · ${esc(o.location)}<br>` +
          `${esc(o.areaHa)} ha · ${esc(o.variety)} · maturité ${esc(o.maturity)}<br>` +
          `<b>${esc(progressOf(o))} %</b> — ${esc(o.harvestedKg)} / ${esc(o.estimatedKg)} kg<br>` +
          `<span style="color:${color};font-weight:700">● ${esc(ORCHARD_STATUS_LABEL[o.status])}</span>`)
        .addTo(this.layer);
      this.markers.set(o.id, marker);
      bounds.push([o.lat, o.lng]);
    }
    for (const p of points) {
      L.marker([p.lat, p.lng], {
        icon: L.divIcon({ className: '', iconSize: [20, 20], iconAnchor: [10, 10], html: '<div class="tl-pin cp"></div>' }),
        title: p.name,
      }).bindPopup(`<b>${esc(p.name)}</b><br>Point de collecte`).addTo(this.layer);
      bounds.push([p.lat, p.lng]);
    }
    if (bounds.length) this.map?.fitBounds(bounds, { padding: [30, 30], maxZoom: 11 });
  }
}
