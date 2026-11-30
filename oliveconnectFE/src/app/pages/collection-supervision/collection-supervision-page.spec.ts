import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import * as L from 'leaflet';
import { CollectionPoint, CollectionSupervision } from '../../models/collection-supervision.model';
import { CollectionSupervisionPage, isLocated } from './collection-supervision-page';

const API = 'http://localhost:8080/api/collection-supervision';

/** Jeu de test (uniquement dans ce fichier) : 3 terminées, 1 en cours, 2 planifiées, 1 sans coordonnées. */
function point(overrides: Partial<CollectionPoint>): CollectionPoint {
  return {
    tourId: 'a1b2c3d4-0000-0000-0000-000000000001', requestId: crypto.randomUUID(), orchardId: crypto.randomUUID(),
    orchardName: 'Verger', farmerName: 'Agriculteur', region: 'Sfax', latitude: 34.7, longitude: 10.7,
    status: 'COMPLETED', scheduledDate: '2026-11-28T08:00:00Z', teamLeaderName: null, pressoirName: null,
    estimatedKg: null, collectedKg: null, vehicles: [], ...overrides,
  };
}

function response(points: CollectionPoint[]): CollectionSupervision {
  return {
    from: '2026-11-24', to: '2026-11-30', upcomingTo: '2026-12-14', granularity: 'DAY',
    summary: {
      inProgressCount: 1, completedCount: 3, plannedCount: 2, collectedKg: 5000, averageDurationMinutes: 75,
      measuredDurations: 2, previousCompletedCount: null, previousCollectedKg: null,
    },
    points,
    distribution: { totalKg: 5000, unallocatedKg: 0, byOrchard: [], byRegion: [], byStatus: [] },
    evolution: [], recentOperations: [],
  };
}

const POINTS: CollectionPoint[] = [
  point({ orchardName: 'El Manzel', latitude: 35.6, longitude: 10.9, status: 'COMPLETED', collectedKg: 2800, estimatedKg: 3000,
    teamLeaderName: 'Sami', pressoirName: 'Huilerie Sahel', vehicles: [{ category: 'TRACTOR', name: 'TR-12' }] }),
  point({ orchardName: 'Agareb', latitude: 34.74, longitude: 10.53, status: 'COMPLETED', collectedKg: 1200 }),
  point({ orchardName: 'Sfax Nord', latitude: 34.9, longitude: 10.75, status: 'COMPLETED', collectedKg: 1000 }),
  point({ orchardName: 'Sfax Nord', latitude: 34.9, longitude: 10.75, status: 'IN_PROGRESS', estimatedKg: 900,
    tourId: 'ffeeddcc-0000-0000-0000-000000000002' }),
  point({ orchardName: 'Sakiet Ezzit', latitude: 34.8, longitude: 10.76, status: 'PLANNED', estimatedKg: 3000 }),
  point({ orchardName: 'Sakiet Ezzit', latitude: 34.8, longitude: 10.76, status: 'PLANNED', estimatedKg: 500 }),
  point({ orchardName: 'Sans GPS', latitude: null, longitude: null, status: 'PLANNED' }),
];

describe('CollectionSupervisionPage — carte', () => {
  let fixture: ComponentFixture<CollectionSupervisionPage>;
  let page: CollectionSupervisionPage;
  let http: HttpTestingController;
  let host: HTMLElement;
  let consoleError: jasmine.Spy;

  const markers = () => Array.from(host.querySelectorAll<HTMLElement>('.cs-marker'));
  const statusesShown = () => markers().map((m) => m.dataset['status']).sort();
  const filterButton = (value: string) => host.querySelector<HTMLButtonElement>(`.map-filters button[data-filter="${value}"]`)!;
  const leafletMap = () => (page as unknown as { map: L.Map }).map;
  /** Attend la fin des animations Leaflet (zoom / déplacement). */
  const settle = () => new Promise<void>((resolve) => setTimeout(resolve, 600));
  const lastPopup = () => Array.from(host.querySelectorAll('.cs-popup')).at(-1)!;
  const flush = (body: CollectionSupervision | null, status = 200) => {
    const req = http.expectOne((r) => r.url === API);
    if (status === 200) req.flush(body); else req.flush({ error: 'Erreur serveur simulée' }, { status, statusText: 'KO' });
    fixture.detectChanges();
  };

  beforeEach(async () => {
    consoleError = spyOn(console, 'error').and.callThrough();
    await TestBed.configureTestingModule({
      imports: [CollectionSupervisionPage],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();
    fixture = TestBed.createComponent(CollectionSupervisionPage);
    page = fixture.componentInstance;
    host = fixture.nativeElement;
    document.body.style.width = '1400px';
    fixture.detectChanges();
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    http.verify();
    fixture.destroy();
  });

  it('affiche un état de chargement puis les marqueurs aux coordonnées réelles', () => {
    expect(host.querySelector('.map-state')?.textContent).toContain('Chargement des collectes');
    flush(response(POINTS));

    expect(host.querySelector('.map-state')).toBeNull();
    // 6 collectes géolocalisées → 5 marqueurs (2 planifiées au même verger regroupées).
    expect(markers().length).toBe(5);
    const latLngs = (page as unknown as { markerLayer: L.LayerGroup }).markerLayer.getLayers()
      .map((layer) => (layer as L.Marker).getLatLng());
    expect(latLngs.every((ll) => POINTS.some((p) => p.latitude === ll.lat && p.longitude === ll.lng))).toBeTrue();
    expect(host.querySelector('.map-caption')?.textContent).toContain('1 collecte sans coordonnées');
  });

  it('calcule les compteurs à partir des données', () => {
    flush(response(POINTS));
    expect(filterButton('ALL').textContent).toContain('6');
    expect(filterButton('IN_PROGRESS').textContent).toContain('1');
    expect(filterButton('COMPLETED').textContent).toContain('3');
    expect(filterButton('PLANNED').textContent).toContain('2');
    const legend = Array.from(host.querySelectorAll('.map-legend button')).map((b) => b.textContent!.replace(/\s+/g, ''));
    expect(legend).toEqual(['Collecteterminée3', 'Collecteencours1', 'Collecteplanifiée2']);
  });

  it('filtre réellement les marqueurs à chaque clic sur la barre de filtres', () => {
    flush(response(POINTS));

    filterButton('IN_PROGRESS').click();
    fixture.detectChanges();
    expect(statusesShown()).toEqual(['IN_PROGRESS']);
    expect(filterButton('IN_PROGRESS').classList).toContain('on');
    expect(filterButton('ALL').classList).not.toContain('on');

    filterButton('COMPLETED').click();
    fixture.detectChanges();
    expect(statusesShown()).toEqual(['COMPLETED', 'COMPLETED', 'COMPLETED']);

    filterButton('PLANNED').click();
    fixture.detectChanges();
    expect(statusesShown()).toEqual(['PLANNED']);
    expect(markers()[0].querySelector('b')?.textContent).toBe('2');

    filterButton('ALL').click();
    fixture.detectChanges();
    expect(markers().length).toBe(5);
    expect(host.querySelectorAll('.map-filters button.on').length).toBe(1);
  });

  it('utilise la même logique dans la légende (second clic : toutes)', () => {
    flush(response(POINTS));
    const legendButton = () => host.querySelector<HTMLButtonElement>('.map-legend button[data-status="PLANNED"]')!;
    legendButton().click();
    fixture.detectChanges();
    expect(statusesShown()).toEqual(['PLANNED']);
    expect(filterButton('PLANNED').classList).toContain('on');
    expect(host.querySelectorAll('.map-legend button.dim').length).toBe(2);
    legendButton().click();
    fixture.detectChanges();
    expect(markers().length).toBe(5);
    expect(filterButton('ALL').classList).toContain('on');
  });

  it('décale à l’écran deux statuts au même verger sans changer leurs coordonnées', () => {
    flush(response(POINTS));
    const layers = (page as unknown as { markerLayer: L.LayerGroup }).markerLayer.getLayers() as L.Marker[];
    const sfax = layers.filter((m) => m.getLatLng().lat === 34.9);
    expect(sfax.length).toBe(2);
    const anchors = sfax.map((m) => (m.options.icon!.options as L.DivIconOptions).iconAnchor as L.PointTuple);
    expect(anchors[0][0]).not.toBe(anchors[1][0]);
  });

  it('ouvre une popup avec les seules informations réelles de la collecte', () => {
    flush(response(POINTS));
    filterButton('COMPLETED').click();
    fixture.detectChanges();
    const manzel = host.querySelector<HTMLElement>('.leaflet-marker-icon[title^="El Manzel"]')!;
    manzel.click();
    const popup = host.querySelector('.cs-popup')!;
    expect(popup).withContext('popup ouverte').not.toBeNull();
    const text = popup.textContent!.replace(/\s+/g, ' ');
    expect(text).toContain('El Manzel');
    expect(text).toContain('TRN-A1B2C3D4');
    expect(text).toContain('Terminée');
    expect(text).toContain('2 800 kg');
    expect(text).toContain('sur 3 000 kg prévus');
    expect(text).toContain('Tracteur TR-12');
    expect(text).toContain('Huilerie Sahel');
    expect(text).toContain('Sami');

    // Collecte sans véhicule ni destination : lignes absentes, rien d'inventé.
    leafletMap().closePopup();
    host.querySelector<HTMLElement>('.leaflet-marker-icon[title^="Agareb"]')!.click();
    const other = lastPopup().textContent!;
    expect(other).toContain('Agareb');
    expect(other).not.toContain('Véhicules');
    expect(other).not.toContain('Destination');
    expect(other).not.toContain('Responsable');
  });

  it('recadre sur les collectes visibles (fitBounds) et le bouton Recentrer fonctionne', async () => {
    flush(response(POINTS));
    await settle();
    const map = leafletMap();
    const visible = POINTS.filter(isLocated);
    expect(visible.every((p) => map.getBounds().contains([p.latitude!, p.longitude!]))).toBeTrue();

    map.setView([36.8, 10.18], 12, { animate: false }); // l'utilisateur part sur Tunis
    expect(map.getBounds().contains([35.6, 10.9])).toBeFalse();
    host.querySelector<HTMLElement>('.cs-recenter a')!.click();
    await settle();
    expect(visible.every((p) => map.getBounds().contains([p.latitude!, p.longitude!]))).toBeTrue();

    // Filtre « En cours » : une seule collecte → centrée avec un zoom de parcelle.
    filterButton('IN_PROGRESS').click();
    fixture.detectChanges();
    await settle();
    expect(map.getZoom()).toBe(16);
    expect(map.getCenter().distanceTo([34.9, 10.75])).toBeLessThan(5);
  });

  it('zoome avec les contrôles + et −', async () => {
    flush(response(POINTS));
    await settle();
    const map = leafletMap();
    const zoom = map.getZoom();
    host.querySelector<HTMLElement>('.leaflet-control-zoom-in')!.click();
    await settle();
    expect(map.getZoom()).toBe(zoom + 1);
    host.querySelector<HTMLElement>('.leaflet-control-zoom-out')!.click();
    await settle();
    host.querySelector<HTMLElement>('.leaflet-control-zoom-out')!.click();
    await settle();
    expect(map.getZoom()).toBe(zoom - 1);
  });

  it('change réellement de fond de carte', () => {
    flush(response(POINTS));
    expect(host.querySelector('.cs-tiles-satellite')).not.toBeNull();
    const buttons = Array.from(host.querySelectorAll<HTMLButtonElement>('.cs-layers button'));
    buttons.find((b) => b.textContent === 'Plan')!.click();
    expect(host.querySelector('.cs-tiles-satellite')).toBeNull();
    expect(host.querySelector('.cs-tiles-plan')).not.toBeNull();
    buttons.find((b) => b.textContent === 'Noms')!.click();
    expect(host.querySelector('.cs-tiles-labels')).not.toBeNull();
    buttons.find((b) => b.textContent === 'Satellite')!.click();
    expect(host.querySelector('.cs-tiles-satellite')).not.toBeNull();
    expect(host.querySelector('.cs-tiles-plan')).toBeNull();
  });

  it('affiche l’état vide du filtre et permet de revenir à toutes les collectes', () => {
    flush(response(POINTS.filter((p) => p.status !== 'IN_PROGRESS')));
    filterButton('IN_PROGRESS').click();
    fixture.detectChanges();
    expect(markers().length).toBe(0);
    expect(host.querySelector('.map-state')?.textContent).toContain('Aucune collecte correspondant à ce filtre.');
    host.querySelector<HTMLButtonElement>('.map-state button')!.click();
    fixture.detectChanges();
    expect(markers().length).toBe(4);
  });

  it('distingue période vide et collectes sans coordonnées', () => {
    flush(response([]));
    expect(host.querySelector('.map-state')?.textContent).toContain('Aucune collecte sur les 7 jours');
    page.setDays(30);
    flush(response([point({ latitude: null, longitude: null }), point({ latitude: 0, longitude: 0 })]));
    expect(host.querySelector('.map-state')?.textContent).toContain('Aucune collecte géolocalisée');
    expect(markers().length).toBe(0);
  });

  it('affiche l’erreur et réessaie', () => {
    flush(null, 500);
    const state = host.querySelector('.map-state.error')!;
    expect(state.textContent).toContain('Erreur serveur simulée');
    state.querySelector<HTMLButtonElement>('button')!.click();
    fixture.detectChanges();
    flush(response(POINTS));
    expect(markers().length).toBe(5);
  });

  it('affiche les marqueurs même si la réponse ne contient pas encore la liste des véhicules', () => {
    const legacy = POINTS.map(({ vehicles, ...rest }) => rest) as unknown as CollectionPoint[];
    flush(response(legacy));
    expect(markers().length).toBe(5);
    host.querySelector<HTMLElement>('.leaflet-marker-icon[title^="El Manzel"]')!.click();
    expect(host.querySelector('.cs-popup')?.textContent).toContain('El Manzel');
    filterButton('PLANNED').click();
    fixture.detectChanges();
    expect(statusesShown()).toEqual(['PLANNED']);
  });

  it('ne produit aucune erreur console', () => {
    flush(response(POINTS));
    ['IN_PROGRESS', 'COMPLETED', 'PLANNED', 'ALL'].forEach((value) => { filterButton(value).click(); fixture.detectChanges(); });
    host.querySelector<HTMLElement>('.leaflet-marker-icon')!.click();
    expect(consoleError).not.toHaveBeenCalled();
  });
});
