import {
  AfterViewInit, Component, ElementRef, HostListener, OnDestroy, OnInit, ViewChild, computed, effect, inject, signal,
} from '@angular/core';
import { lang, locale, translate } from '../../i18n/i18n.service';
import { LocaleNumberPipe, TranslatePipe } from '../../i18n/i18n.pipes';
import { LanguageSwitcher } from '../../i18n/language-switcher';
import { RouterLink } from '@angular/router';
import * as L from 'leaflet';
import { PublicService } from '../../services/public.service';
import { PublicOrchard, PublicOrchardStatus, PublicStats } from '../../models/public-orchard.model';
import { MaturityStatus } from '../../models/orchard.model';

type MaturityFilter = 'ALL' | MaturityStatus;
type StatusFilter = 'ALL' | Exclude<PublicOrchardStatus, 'INACTIVE'>;

interface MaturityStyle { label: string; color: string; }

interface ShowcaseCard {
  key: string;
  tag: string;
  title: string;
  highlight: string;
  text: string;
  action: string;
  target: string;
}

/** Couleurs des marqueurs (vert = faible, rouge = optimale), pour les niveaux fournis par l'API. */
const MATURITY: Record<MaturityStatus, MaturityStyle> = {
  NOT_READY: { get label() { return translate('pub.maturity.NOT_READY'); }, color: '#4f9a3a' },
  OPTIMAL: { get label() { return translate('pub.maturity.OPTIMAL'); }, color: '#d64541' },
  URGENT: { get label() { return translate('pub.maturity.URGENT'); }, color: '#8e2c48' },
  UNKNOWN: { get label() { return translate('pub.maturity.UNKNOWN'); }, color: '#9aa59c' },
};

const STATUS_LABEL: Record<PublicOrchardStatus, string> = {
  get ACTIVE() { return translate('pub.status.ACTIVE'); },
  get HARVESTING() { return translate('pub.status.HARVESTING'); },
  get INACTIVE() { return translate('pub.status.INACTIVE'); },
};

/** Variétés tunisiennes proposées dans le filtre, complétées par celles réellement déclarées. */
const REFERENCE_VARIETIES = ['Chemlali', 'Koroneiki', 'Oueslati'];
const SFAX: L.LatLngTuple = [34.74, 10.76];

@Component({
  selector: 'app-public-home-page',
  imports: [LocaleNumberPipe, TranslatePipe, LanguageSwitcher, RouterLink],
  templateUrl: './public-home-page.html',
  styleUrls: ['./public-home-page.css', './public-showcase.css'],
})
export class PublicHomePage implements OnInit, AfterViewInit, OnDestroy {
  private readonly publicService = inject(PublicService);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);

  @ViewChild('mapElement', { static: true }) private mapElement!: ElementRef<HTMLDivElement>;

  readonly currentYear = new Date().getFullYear();
  readonly maturityLegend = (['NOT_READY', 'OPTIMAL', 'URGENT', 'UNKNOWN'] as MaturityStatus[])
    .map((key) => ({ key, get label() { return MATURITY[key].label; }, color: MATURITY[key].color }));

  // ---------- Bannière : 3 images qui se succèdent (1.jpeg, 2.jpeg, 3.jpeg)
  readonly heroSlides = [0, 1, 2];
  readonly activeSlide = signal(0);

  // ---------- Galerie sous « Découvrez nos vergers » (o1, o2, o3)
  readonly gallery: ShowcaseCard[] = (
    [['o1', 'engagement', true], ['o3', 'map-title', false], ['o2', 'fonctionnement', true]] as const
  ).map(([key, target, highlighted]) => ({
    key,
    target,
    get tag() { return translate(`pub.gal.${key}.tag`); },
    get title() { return translate(`pub.gal.${key}.title`); },
    get highlight() { return highlighted ? translate(`pub.gal.${key}.highlight`) : ''; },
    get text() { return translate(`pub.gal.${key}.text`); },
    get action() { return translate(`pub.gal.${key}.action`); },
  }));
  /** Les 3 cartes visibles, décalées d'un cran à chaque défilement. */
  readonly showcaseCards = computed(() =>
    this.gallery.map((_, i) => this.gallery[(i + this.activePhoto()) % this.gallery.length]));
  readonly activePhoto = signal(0);

  // ---------- Navigation
  readonly scrolled = signal(false);
  readonly menuOpen = signal(false);

  // ---------- Données
  readonly orchards = signal<PublicOrchard[]>([]);
  readonly orchardsLoading = signal(true);
  readonly orchardsError = signal<string | null>(null);
  readonly stats = signal<PublicStats | null>(null);
  readonly statsLoading = signal(true);
  readonly statsError = signal(false);

  // ---------- Filtres de la carte
  readonly varietyFilter = signal('ALL');
  readonly maturityFilter = signal<MaturityFilter>('ALL');
  readonly statusFilter = signal<StatusFilter>('ALL');

  readonly varietyOptions = computed(() => {
    const names = new Map<string, string>();
    for (const name of [...REFERENCE_VARIETIES, ...(this.stats()?.varieties ?? [])]) {
      names.set(name.toLocaleLowerCase('fr'), name);
    }
    return [...names.values()];
  });

  readonly filteredOrchards = computed(() => {
    const variety = this.varietyFilter().toLocaleLowerCase('fr');
    const maturity = this.maturityFilter();
    const status = this.statusFilter();
    return this.orchards().filter((orchard) =>
      (variety === 'all' || (orchard.oliveVarieties ?? '').toLocaleLowerCase('fr').includes(variety))
      && (maturity === 'ALL' || orchard.maturityStatus === maturity)
      && (status === 'ALL' || orchard.orchardStatus === status));
  });

  readonly locatedOrchards = computed(() =>
    this.filteredOrchards().filter((o) => o.approxLatitude != null && o.approxLongitude != null));

  readonly hasFilters = computed(() =>
    this.varietyFilter() !== 'ALL' || this.maturityFilter() !== 'ALL' || this.statusFilter() !== 'ALL');

  // ---------- Chiffres animés
  readonly shownOrchards = signal(0);
  readonly shownMills = signal(0);
  readonly shownVarieties = signal(0);
  readonly shownHarvest = signal(0);

  /** Récolte de la campagne en tonnes si ≥ 1 t, sinon en kg. */
  readonly harvestUnit = computed(() => ((this.stats()?.harvestedKgSeason ?? 0) >= 1000 ? 't' : 'kg'));
  readonly seasonLabel = computed(() => {
    const start = this.stats()?.seasonStart;
    if (!start) return translate('pub.seasonCurrent');
    const year = Number(start.slice(0, 4));
    return translate('pub.season', { from: year, to: year + 1 });
  });

  private map?: L.Map;
  private markerLayer?: L.LayerGroup;
  private observer?: IntersectionObserver;
  private countFrame?: number;
  private heroTimer?: ReturnType<typeof setInterval>;
  private galleryTimer?: ReturnType<typeof setInterval>;
  private galleryPaused = false;
  private static readonly HERO_DELAY_MS = 6000;
  private static readonly GALLERY_DELAY_MS = 5000;

  constructor() {
    // Relit la langue : les infobulles sont régénérées lors d'un changement de langue.
    effect(() => {
      lang();
      this.renderMarkers(this.locatedOrchards());
    });
    effect(() => {
      const stats = this.stats();
      if (stats) this.animateCounts(stats);
    });
  }

  ngOnInit(): void {
    this.startHeroTimer();
    this.startGalleryTimer();
    this.publicService.findOrchards().subscribe({
      next: (orchards) => {
        this.orchards.set(orchards);
        this.orchardsLoading.set(false);
      },
      error: () => {
        this.orchardsError.set('pub.orchardsErr');
        this.orchardsLoading.set(false);
      },
    });
    this.publicService.stats().subscribe({
      next: (stats) => {
        this.stats.set(stats);
        this.statsLoading.set(false);
      },
      error: () => {
        this.statsError.set(true);
        this.statsLoading.set(false);
      },
    });
  }

  ngAfterViewInit(): void {
    this.initMap();
    this.initReveal();
    this.onScroll();
  }

  ngOnDestroy(): void {
    this.observer?.disconnect();
    clearInterval(this.heroTimer);
    clearInterval(this.galleryTimer);
    if (this.countFrame) cancelAnimationFrame(this.countFrame);
    this.map?.remove();
  }

  // ------------------------------------------------------------------ navigation

  @HostListener('window:scroll')
  onScroll(): void {
    this.scrolled.set(window.scrollY > 12);
  }

  @HostListener('window:keydown.escape')
  closeMenu(): void {
    this.menuOpen.set(false);
  }

  /** Défilement fluide vers une section de la page (ancres de la navbar). */
  goTo(event: Event, id: string): void {
    event.preventDefault();
    this.menuOpen.set(false);
    const reduce = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
    document.getElementById(id)?.scrollIntoView({ behavior: reduce ? 'auto' : 'smooth', block: 'start' });
  }

  // ------------------------------------------------------------------ bannière et galerie

  /** Changement manuel d'image : relance le compte à rebours. */
  goToSlide(index: number): void {
    this.activeSlide.set(index);
    this.startHeroTimer();
  }

  goToPhoto(index: number): void {
    const count = this.gallery.length;
    this.activePhoto.set((index + count) % count);
    this.startGalleryTimer();
  }

  /** La galerie s'arrête au survol pour laisser le temps de regarder l'image. */
  pauseGallery(paused: boolean): void {
    this.galleryPaused = paused;
  }

  private startHeroTimer(): void {
    clearInterval(this.heroTimer);
    this.heroTimer = setInterval(
      () => this.activeSlide.update((i) => (i + 1) % this.heroSlides.length),
      PublicHomePage.HERO_DELAY_MS,
    );
  }

  private startGalleryTimer(): void {
    clearInterval(this.galleryTimer);
    this.galleryTimer = setInterval(() => {
      if (!this.galleryPaused) this.activePhoto.update((i) => (i + 1) % this.gallery.length);
    }, PublicHomePage.GALLERY_DELAY_MS);
  }

  resetFilters(): void {
    this.varietyFilter.set('ALL');
    this.maturityFilter.set('ALL');
    this.statusFilter.set('ALL');
  }

  maturityLabel(status: MaturityStatus): string {
    return MATURITY[status]?.label ?? status;
  }

  markerColor(status: MaturityStatus): string {
    return (MATURITY[status] ?? MATURITY.UNKNOWN).color;
  }

  statusLabel(status: PublicOrchardStatus | null): string {
    return status ? STATUS_LABEL[status] : translate('common.notProvidedMasc');
  }

  // ------------------------------------------------------------------ carte

  private initMap(): void {
    this.map = L.map(this.mapElement.nativeElement, { scrollWheelZoom: false, zoomControl: true })
      .setView(SFAX, 9);
    L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
      maxZoom: 18,
      attribution: '&copy; OpenStreetMap',
    }).addTo(this.map);
    this.markerLayer = L.layerGroup().addTo(this.map);
    this.renderMarkers(this.locatedOrchards());
    // La carte est dans une section animée : recalcule sa taille une fois affichée.
    setTimeout(() => this.map?.invalidateSize(), 400);
  }

  private renderMarkers(orchards: PublicOrchard[]): void {
    if (!this.map || !this.markerLayer) return;
    this.markerLayer.clearLayers();
    const points: L.LatLngTuple[] = [];
    for (const orchard of orchards) {
      const point: L.LatLngTuple = [orchard.approxLatitude!, orchard.approxLongitude!];
      points.push(point);
      const style = MATURITY[orchard.maturityStatus] ?? MATURITY.UNKNOWN;
      L.circleMarker(point, {
        radius: 9, color: '#fff', weight: 2.5, fillColor: style.color, fillOpacity: .95,
      })
        .bindPopup(this.popupHtml(orchard, style), { className: 'oc-public-popup', maxWidth: 260 })
        .addTo(this.markerLayer);
    }
    if (points.length > 1) {
      this.map.fitBounds(L.latLngBounds(points), { padding: [40, 40], maxZoom: 12 });
    } else if (points.length === 1) {
      this.map.setView(points[0], 11);
    } else {
      this.map.setView(SFAX, 9);
    }
  }

  /** Infobulle publique : uniquement des informations non personnelles. */
  private popupHtml(orchard: PublicOrchard, style: MaturityStyle): string {
    const esc = (value: unknown) => String(value ?? '').replace(/[&<>"']/g, (c) =>
      ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[c]!);
    const area = Number(orchard.area).toLocaleString(locale(), { maximumFractionDigits: 2 });
    return `
      <div class="pp">
        <strong class="pp-title">${esc(orchard.name)}</strong>
        <span class="pp-zone">${esc(orchard.delegation)} · ${esc(orchard.governorate)}</span>
        <dl>
          <dt>${esc(translate('map.area'))}</dt><dd>${esc(area)} ha</dd>
          <dt>${esc(translate('tl.variety'))}</dt><dd>${esc(orchard.oliveVarieties || translate('common.notProvided'))}</dd>
          <dt>${esc(translate('tl.maturity'))}</dt><dd><i style="background:${style.color}"></i>${esc(style.label)}</dd>
          <dt>${esc(translate('common.status'))}</dt><dd>${esc(this.statusLabel(orchard.orchardStatus))}</dd>
        </dl>
      </div>`;
  }

  // ------------------------------------------------------------------ animations

  private animateCounts(stats: PublicStats): void {
    const harvest = stats.harvestedKgSeason ?? 0;
    const targets = {
      orchards: stats.orchardCount,
      mills: stats.millCount,
      varieties: stats.varieties.length,
      harvest: harvest >= 1000 ? harvest / 1000 : harvest,
    };
    const apply = (ratio: number) => {
      this.shownOrchards.set(Math.round(targets.orchards * ratio));
      this.shownMills.set(Math.round(targets.mills * ratio));
      this.shownVarieties.set(Math.round(targets.varieties * ratio));
      this.shownHarvest.set(targets.harvest * ratio);
    };
    if (window.matchMedia('(prefers-reduced-motion: reduce)').matches) {
      apply(1);
      return;
    }
    const start = performance.now();
    const duration = 1200;
    const step = (now: number) => {
      const t = Math.min(1, (now - start) / duration);
      apply(1 - Math.pow(1 - t, 3));
      if (t < 1) this.countFrame = requestAnimationFrame(step);
    };
    this.countFrame = requestAnimationFrame(step);
  }

  /** Apparition progressive des sections marquées data-reveal. */
  private initReveal(): void {
    const elements = this.host.nativeElement.querySelectorAll<HTMLElement>('[data-reveal]');
    if (!('IntersectionObserver' in window)) {
      elements.forEach((el) => el.classList.add('is-visible'));
      return;
    }
    this.observer = new IntersectionObserver((entries) => {
      for (const entry of entries) {
        if (entry.isIntersecting) {
          entry.target.classList.add('is-visible');
          this.observer?.unobserve(entry.target);
        }
      }
    }, { threshold: 0.12 });
    elements.forEach((el) => this.observer!.observe(el));
  }
}
