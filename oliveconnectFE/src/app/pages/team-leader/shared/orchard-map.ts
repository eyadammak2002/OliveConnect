import { AfterViewInit, ChangeDetectionStrategy, Component, ElementRef, OnDestroy, effect, input, viewChild } from '@angular/core';
import * as L from 'leaflet';
import { Check, CircleDashed, Clock, LucideIconData, MapPin, Ruler, Scale, Sprout, Truck, User } from 'lucide-angular';
import { translate, enumLabel } from '../../../i18n/i18n.service';
import { TranslatePipe } from '../../../i18n/i18n.pipes';
import { CollectionPoint, FieldOrchard, ORCHARD_STATUS_LABEL, STATUS_TONE, progressOf } from '../team-leader.model';
import { OC_MAP_COLORS, OC_POPUP_OPTIONS, createOliveMap, ocMarkerIcon, ocPopup } from '../../../components/olive-map/olive-map';

const COLORS: Record<string, string> = { grey: '#9aa59c', blue: '#6e963f', orange: '#e9a23b', green: '#164d32' };
const ICONS: Record<string, LucideIconData> = { grey: Clock, blue: Truck, orange: CircleDashed, green: Check };

/** Carte Leaflet au style OliveConnect commun : vergers colorés selon l'avancement de la récolte. */
@Component({
  selector: 'tl-orchard-map',
  imports: [TranslatePipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="oc-map-frame">
      <div #host class="tl-map" [class.tall]="tall()" role="application" [attr.aria-label]="'tl.map.aria' | t"></div>
      <div class="oc-map-legend" [attr.aria-label]="'tl.map.legend' | t">
        <span><i style="background:#9aa59c"></i>{{ 'tl.orchardStatus.TO_HARVEST' | t }}</span>
        <span><i style="background:#6e963f"></i>{{ 'tl.tourStatus.IN_PROGRESS' | t }}</span>
        <span><i style="background:#e9a23b"></i>{{ 'tl.map.partial' | t }}</span>
        <span><i style="background:#164d32"></i>{{ 'tl.harvested' | t }}</span>
        @if (points().length) { <span><i class="square" style="background:#7c3aed"></i>{{ 'tl.map.point' | t }}</span> }
      </div>
    </div>
    @if (missing() > 0) { <p style="font-size:12.5px;color:#5f6f62;margin-top:6px">{{ 'tl.map.missing' | t: { count: missing() } }}</p> }`,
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
    this.map = createOliveMap(this.host().nativeElement, {
      center: [34.74, 10.76],
      zoom: 9,
      recenter: { title: () => translate('tl.map.recenter'), onClick: () => this.fit() },
    });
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

  private bounds: L.LatLngTuple[] = [];

  private draw(orchards: FieldOrchard[], points: CollectionPoint[]): void {
    this.layer.clearLayers();
    this.markers.clear();
    const bounds: L.LatLngTuple[] = [];
    for (const o of orchards.filter((x) => this.hasCoords(x))) {
      const tone = STATUS_TONE[o.status];
      const color = COLORS[tone];
      const rows = [
        { icon: User, label: translate('tl.farmer'), value: o.farmer },
        { icon: Sprout, label: translate('tl.variety'), value: o.variety },
        { icon: Sprout, label: translate('tl.maturity'), value: enumLabel('tlMaturity', o.maturity) },
      ];
      if (o.areaHa !== null) rows.push({ icon: Ruler, label: translate('tl.area'), value: `${o.areaHa} ha` });
      const marker = L.marker([o.lat, o.lng], {
        icon: ocMarkerIcon({ color, icon: ICONS[tone], pulse: o.status === 'IN_PROGRESS' }),
        title: o.name,
        alt: o.name,
        riseOnHover: true,
      });
      marker
        .bindPopup(() => ocPopup({
          kicker: translate('map.orchard'),
          title: o.name,
          color,
          icon: ICONS[tone],
          badge: { label: ORCHARD_STATUS_LABEL[o.status], color },
          highlight: {
            icon: Scale,
            value: `${progressOf(o)} %`,
            label: translate('tl.map.harvestedLow'),
            note: `${o.harvestedKg} / ${o.estimatedKg} kg`,
          },
          rows,
        }), OC_POPUP_OPTIONS)
        .addTo(this.layer);
      this.markers.set(o.id, marker);
      bounds.push([o.lat, o.lng]);
    }
    for (const p of points) {
      L.marker([p.lat, p.lng], {
        icon: ocMarkerIcon({ color: OC_MAP_COLORS.violet, icon: MapPin, size: 30, shape: 'square' }),
        title: p.name,
        alt: p.name,
      }).bindPopup(() => ocPopup({ kicker: translate('tl.map.point'), title: p.name, color: OC_MAP_COLORS.violet, icon: MapPin }),
        OC_POPUP_OPTIONS).addTo(this.layer);
      bounds.push([p.lat, p.lng]);
    }
    this.bounds = bounds;
    this.fit();
  }

  private fit(): void {
    if (this.bounds.length) this.map?.fitBounds(this.bounds, { padding: [40, 40], maxZoom: 15 });
  }
}
