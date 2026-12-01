import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, TestRequest, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { AdminStats, Kpi, OrchardRank } from '../../models/admin-stats.model';
import { StatisticsPage } from './statistics-page';

const API = 'http://localhost:8080/api/admin/stats';

/** Jeu de test (uniquement dans ce fichier), transmis par le faux backend HTTP. */
function orchard(i: number, tonnes: number | null, status: 'ACTIVE' | 'INACTIVE' = 'ACTIVE'): OrchardRank {
  return {
    orchardId: `o-${i}`, name: `Verger ${String(i).padStart(2, '0')}`, farmerName: `Agriculteur ${i}`, region: i % 2 ? 'Sfax' : 'Mahdia',
    harvestedTonnes: tonnes, estimatedTonnes: tonnes === null ? null : tonnes + 1, collectes: 2, completedCollectes: 1,
    contributionPercent: tonnes ? Math.round(tonnes / 40 * 1000) / 10 : null,
    previousHarvestedTonnes: 1, variationPercent: tonnes ? 50 : -100, lastCollecteDay: '2026-11-20', status,
  };
}

function kpi(value: number | null, previous: number | null, variation: number | null, sparkline: (number | null)[], total: number | null = null,
             coverage: string | null = null): Kpi {
  return { value, previous, variationPercent: variation, sparkline, total, coverage };
}

function stats(overrides: Partial<AdminStats> = {}): AdminStats {
  const ranking = [orchard(1, 12), orchard(2, 8), orchard(3, 6), orchard(4, 5), orchard(5, 4), orchard(6, 3), orchard(7, 2),
    { ...orchard(8, null), variationPercent: null }, ...Array.from({ length: 5 }, (_, i) => orchard(9 + i, null, 'INACTIVE'))];
  const point = (from: string, to: string, h: number | null, c: number | null, r: number, n: number, ph: number | null, pc: number | null) =>
    ({ from, to, harvestedTonnes: h, collectedTonnes: c, receivedTonnes: r, completedCollectes: n, previousHarvestedTonnes: ph,
      previousCollectedTonnes: pc, previousReceivedTonnes: r ? r - 1 : 0, previousCompletedCollectes: n ? n - 1 : 0 });
  return {
    period: { type: 'SEASON', from: '2026-09-01', to: '2026-11-30', previousFrom: '2025-09-01', previousTo: '2025-11-30',
      granularity: 'WEEK', generatedAt: '2026-11-30T10:00:00Z', dataUpdatedAt: '2026-11-30T09:15:00Z' },
    filters: { millId: null, mills: [{ id: 'm-1', name: 'Huilerie Sahel', active: true }, { id: 'm-2', name: 'Pressoir Agareb', active: true }] },
    kpis: {
      harvested: kpi(40, 32, 25, [2, 5, null, 12, 12]),
      collected: kpi(38.5, 30, 28.3, [2, 5, 9, 11, 11.5], null, '2 collecte(s) terminée(s) sans quantité déclarée'),
      received: kpi(35.5, null, null, [0, 4, 8, 10, 13.5]),
      collectes: kpi(18, 20, -10, [1, 3, 5, 4, 5], 24),
      orchards: kpi(8, 9, -11.1, [2, 3, 4, 5, 6], 13),
    },
    activity: [
      point('2026-09-01', '2026-09-07', 2, 2, 1, 2, 1, 1),
      point('2026-09-08', '2026-09-14', 5, 5, 4, 5, 3, 3),
      point('2026-09-15', '2026-09-21', null, 9, 8, 4, 6, 6),
      point('2026-09-22', '2026-09-28', 12, 11, 10, 4, 10, 9),
      point('2026-09-29', '2026-10-05', 12, 11.5, 12.5, 3, 12, 11),
    ],
    orchards: { totalTonnes: 40, totalOrchards: 13, activeOrchards: 8, orchardsWithHarvest: 7, ranking },
    pressoirs: {
      items: [
        { id: 'm-1', name: 'Huilerie Sahel', active: true, collectes: 14, receipts: 14, refusedReceipts: 1, receivedTonnes: 22, refusedTonnes: 1.5,
          capacityTonnes: 21, loadPercent: 104.8, remainingTonnes: 0, dailyCapacityTonnes: 0.23, availableTonnes: 0.1,
          capacityUpdatedAt: '2026-11-29T08:00:00Z', averageAcidity: 0.5 },
        { id: 'm-2', name: 'Pressoir Agareb', active: true, collectes: 9, receipts: 9, refusedReceipts: 0, receivedTonnes: 13.5, refusedTonnes: 0,
          capacityTonnes: 40, loadPercent: 33.8, remainingTonnes: 26.5, dailyCapacityTonnes: 0.44, availableTonnes: 0.4,
          capacityUpdatedAt: null, averageAcidity: 0.56 },
      ],
      totalCapacityTonnes: 61, totalReceivedTonnes: 35.5, averageLoadPercent: 69.3, mostLoadedId: 'm-1', mostAvailableId: 'm-2',
    },
    quality: {
      totalLots: 23, previousTotalLots: 20, totalTonnes: 36.5, dominant: 'EXCELLENT', goodSharePercent: 82.2, previousGoodSharePercent: 74,
      averageAcidity: 0.52, previousAverageAcidity: 0.61,
      items: [
        { quality: 'EXCELLENT', label: 'Excellente', lots: 12, tonnes: 20, percent: 54.8, lotsPercent: 52.2, previousLots: 10, previousPercent: 50, previousLotsPercent: 50 },
        { quality: 'GOOD', label: 'Bonne', lots: 6, tonnes: 10, percent: 27.4, lotsPercent: 26.1, previousLots: 5, previousPercent: 24, previousLotsPercent: 25 },
        { quality: 'AVERAGE', label: 'Moyenne', lots: 5, tonnes: 6.5, percent: 17.8, lotsPercent: 21.7, previousLots: 5, previousPercent: 26, previousLotsPercent: 25 },
      ],
      trend: [
        { from: '2026-09-01', to: '2026-09-07', receivedTonnes: 1, lots: 1, goodSharePercent: 100, averageAcidity: 0.4 },
        { from: '2026-09-08', to: '2026-09-14', receivedTonnes: 4, lots: 3, goodSharePercent: 75, averageAcidity: 0.5 },
        { from: '2026-09-15', to: '2026-09-21', receivedTonnes: 8, lots: 5, goodSharePercent: null, averageAcidity: null },
        { from: '2026-09-22', to: '2026-09-28', receivedTonnes: 10, lots: 6, goodSharePercent: 80, averageAcidity: 0.55 },
        { from: '2026-09-29', to: '2026-10-05', receivedTonnes: 12.5, lots: 8, goodSharePercent: 85, averageAcidity: 0.52 },
      ],
    },
    collectes: {
      completed: 18, inProgress: 2, planned: 4, cancelled: 1, total: 25, overdue: 1, completionRatePercent: 75, previousCompleted: 20,
      previousCompletionRatePercent: 80, averageDurationMinutes: 135, measuredDurations: 10, collectedTonnes: 38.5, completedWithoutQuantity: 2,
      buckets: [
        { from: '2026-09-01', to: '2026-09-07', completed: 2, inProgress: 0, planned: 1, cancelled: 0 },
        { from: '2026-09-08', to: '2026-09-14', completed: 5, inProgress: 1, planned: 0, cancelled: 1 },
        { from: '2026-09-15', to: '2026-09-21', completed: 4, inProgress: 0, planned: 2, cancelled: 0 },
        { from: '2026-09-22', to: '2026-09-28', completed: 4, inProgress: 1, planned: 0, cancelled: 0 },
        { from: '2026-09-29', to: '2026-10-05', completed: 3, inProgress: 0, planned: 1, cancelled: 0 },
      ],
      items: [
        { tourId: 'aaaabbbb-1', day: '2026-09-09', status: 'COMPLETED', orchardNames: ['Verger 01'], teamLeaderName: 'Sami', pressoirName: 'Huilerie Sahel', collectedTonnes: 3.2, overdue: false },
        { tourId: 'ccccdddd-2', day: '2026-09-12', status: 'IN_PROGRESS', orchardNames: ['Verger 02', 'Verger 03'], teamLeaderName: null, pressoirName: null, collectedTonnes: null, overdue: true },
        { tourId: 'gggghhhh-4', day: '2026-09-13', status: 'CANCELLED', orchardNames: ['Verger 05'], teamLeaderName: null, pressoirName: null, collectedTonnes: null, overdue: false },
        { tourId: 'eeeeffff-3', day: '2026-09-20', status: 'PLANNED', orchardNames: ['Verger 04'], teamLeaderName: null, pressoirName: null, collectedTonnes: null, overdue: false },
      ],
    },
    insights: [
      { code: 'TOP_ORCHARD', severity: 'INFO', title: 'Verger le plus productif', message: 'Verger 01 représente 30 %.', value: '12,00 t', link: '/orchard-map' },
      { code: 'PRESSOIR_HIGH_LOAD', severity: 'CRITICAL', title: 'Pressoir très sollicité', message: 'Huilerie Sahel à 104,8 %.', value: '104,8 %', link: '/mill' },
      { code: 'PRODUCTION_UP', severity: 'SUCCESS', title: 'Production en hausse', message: '40 t contre 32 t.', value: '+25,0 %', link: '/harvest-monitoring' },
    ],
    ...overrides,
  };
}

describe('StatisticsPage', () => {
  let fixture: ComponentFixture<StatisticsPage>;
  let http: HttpTestingController;
  let host: HTMLElement;
  let consoleError: jasmine.Spy;

  const text = (selector: string) => (host.querySelector(selector)?.textContent ?? '').replace(/\s+/g, ' ').trim();
  const all = (selector: string) => Array.from(host.querySelectorAll<HTMLElement>(selector));
  const button = (scope: string, label: string) => all(`${scope} button`).find((b) => b.textContent!.trim().startsWith(label))!;
  const click = (el: HTMLElement) => { el.click(); fixture.detectChanges(); };
  const expectRequest = (params: Record<string, string>): TestRequest => {
    const req = http.expectOne((r) => r.url === API);
    Object.entries(params).forEach(([k, v]) => expect(req.request.params.get(k)).withContext(k).toBe(v));
    return req;
  };
  const flush = (req: TestRequest, body: AdminStats = stats()) => { req.flush(body); fixture.detectChanges(); };

  beforeEach(async () => {
    consoleError = spyOn(console, 'error').and.callThrough();
    await TestBed.configureTestingModule({
      imports: [StatisticsPage],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    }).compileComponents();
    fixture = TestBed.createComponent(StatisticsPage);
    host = fixture.nativeElement;
    http = TestBed.inject(HttpTestingController);
    fixture.detectChanges();
  });

  afterEach(() => http.verify());

  it('affiche cinq KPI issus de données réelles, sans aucune quantité pressée', () => {
    expect(all('.kpi.skeleton').length).toBe(5);
    flush(expectRequest({ period: 'season' }));

    const labels = all('.kpi-row .kpi h2').map((h) => h.textContent!.trim());
    expect(labels).toEqual(['Production récoltée', 'Quantité collectée', 'Réceptionné au pressoir', 'Collectes terminées', 'Vergers actifs']);
    const values = all('.kpi-row .kpi-value').map((v) => v.textContent!.replace(/\s+/g, ''));
    expect(values).toEqual(['40t', '38,5t', '35,5t', '18/24', '8/13']);
    const kpis = all('.kpi-row .kpi').map((k) => k.textContent!.replace(/\s+/g, ' '));
    expect(kpis[0]).toContain('+25 %');
    expect(kpis[1]).toContain('sans quantité déclarée');     // complétude signalée
    expect(kpis[2]).toContain('Non comparable');              // pas de période précédente : pas de % inventé
    expect(kpis[3]).toContain('Taux de réalisation 75 %');
    expect(host.textContent!.toLowerCase()).not.toMatch(/press[ée]e?s?\b(?! ?:)/);
    expect(host.textContent).not.toContain('Pressé');
  });

  it('affiche « Non renseignée » plutôt qu’un zéro quand la donnée est absente', () => {
    const body = stats();
    body.kpis.harvested = kpi(null, 32, null, [null, null, null, null, null]);
    flush(expectRequest({ period: 'season' }), body);
    expect(all('.kpi-row .kpi-value')[0].textContent).toContain('Non renseignée');
    expect(all('.kpi-row .trend')[0].textContent).toContain('Non comparable');
  });

  it('applique chaque filtre global en rechargeant les données', () => {
    flush(expectRequest({ period: 'season' }));
    click(button('.period-tabs', 'Cette semaine'));
    flush(expectRequest({ period: 'week' }));
    click(button('.period-tabs', 'Ce mois'));
    flush(expectRequest({ period: 'month' }));
    click(button('.period-tabs', 'Cette année'));
    flush(expectRequest({ period: 'year' }));
    click(button('.period-tabs', 'Personnalisée'));
    flush(expectRequest({ period: 'custom', from: '2026-09-01', to: '2026-11-30' }));
    const [from] = all('.date-range input') as HTMLInputElement[];
    from.value = '2026-10-01';
    from.dispatchEvent(new Event('change'));
    flush(expectRequest({ period: 'custom', from: '2026-10-01', to: '2026-11-30' }));
    const select = host.querySelector<HTMLSelectElement>('.mill-filter select')!;
    select.value = 'm-2';
    select.dispatchEvent(new Event('change'));
    flush(expectRequest({ period: 'custom', millId: 'm-2' }));
    click(button('.band-chips', 'Mois'));
    flush(expectRequest({ granularity: 'month', millId: 'm-2' }));
    click(host.querySelector<HTMLButtonElement>('.link-btn')!);
    const reset = expectRequest({ period: 'season' });
    expect(reset.request.params.has('millId')).toBeFalse();
    flush(reset);
  });

  it('refuse une période personnalisée inversée sans appeler l’API', () => {
    flush(expectRequest({ period: 'season' }));
    click(button('.period-tabs', 'Personnalisée'));
    flush(expectRequest({ period: 'custom' }));
    const [, to] = all('.date-range input') as HTMLInputElement[];
    to.value = '2026-08-01';
    to.dispatchEvent(new Event('change'));
    fixture.detectChanges();
    expect(text('.state-panel')).toContain('La date de fin doit être postérieure');
  });

  it('trace l’évolution en tonnes avec ruptures, et les collectes terminées sur un axe distinct', () => {
    flush(expectRequest({ period: 'season' }));
    const chart = 'app-stats-activity-chart';
    // Totaux de la vue = somme des points du graphique (intervalle non renseigné exclu, jamais compté à 0).
    expect(all(`${chart} .legend-toggle`).map((b) => b.textContent!.replace(/\s+/g, '')))
      .toEqual(['Récolté31t', 'Collecté38,5t', 'Réceptionné35,5t', 'Collectesterminées18', 'Périodeprécédente']);
    expect(all(`${chart} .activity .plot path.line:not(.previous)`).length).toBe(3);
    // Récolté sans donnée le 15 sept. : tracé interrompu (deux segments « M »), jamais un zéro.
    const harvested = all(`${chart} .activity .plot path.line:not(.previous)`)[0].getAttribute('d')!;
    expect(harvested.match(/M/g)!.length).toBe(2);
    expect(all(`${chart} .xy-chart.count .seg`).length).toBe(5);
    expect(text(`${chart}`)).toContain('Collectes terminées (nombre)');
    click(button(`${chart} .legend-toggles`, 'Collectes terminées'));
    expect(host.querySelector(`${chart} .xy-chart.count`)).toBeNull();
    click(button(`${chart} .legend-toggles`, 'Collecté'));
    expect(all(`${chart} .activity .plot path.line:not(.previous)`).length).toBe(2);
    click(button(`${chart} .chart-actions`, 'Tableau'));
    expect(all(`${chart} tbody tr`)[2].textContent).toContain('non renseigné');
  });

  it('répartit la production récoltée par verger et ouvre le détail au clic', () => {
    flush(expectRequest({ period: 'season' }));
    const legend = all('app-stats-donut').at(0)!.querySelectorAll('.donut-legend li');
    expect(legend.length).toBe(6);
    expect(legend[5].textContent).toContain('Autres vergers (2)');
    click(legend[0].querySelector('button') as HTMLButtonElement);
    expect(text('.drawer h2')).toBe('Verger 01');
    expect(text('.drawer')).toContain('Quantité estimée13 t');
  });

  it('compare les pressoirs sur des métriques enregistrées uniquement', () => {
    flush(expectRequest({ period: 'season' }));
    const panel = 'app-stats-pressoirs';
    expect(text(panel)).toContain('Le plus sollicité');
    expect(text(panel)).toContain('Plus grande capacité disponible');
    expect(text(panel)).toContain('Saturation');
    expect(text(panel)).toContain('104,8 %');
    click(button(`${panel} .seg-control`, 'Poids reçu'));
    expect(all(`${panel} .h-fill`).length).toBe(4);       // accepté + refusé par pressoir
    click(button(`${panel} .seg-control`, 'Réceptions'));
    expect(all(`${panel} .g-bar`).length).toBe(4);       // barres groupées
    expect(text(panel)).toContain('13 acceptées');
    click(button(`${panel} .seg-control`, 'Capacité disponible'));
    expect(all(`${panel} .h-bars strong`)[0].textContent).toContain('Pressoir Agareb');   // trié par capacité déclarée
    expect(text(panel)).toContain('valeur actuelle');
  });

  it('montre la qualité en poids ou en nombre, comparée à la période précédente', () => {
    flush(expectRequest({ period: 'season' }));
    const donut = () => all('app-stats-donut').at(1)!;
    expect(donut().querySelectorAll('.donut-legend li').length).toBe(3);    // catégories enregistrées uniquement
    expect(donut().textContent).toContain('82,2 %');
    expect(all('app-stats-quality-compare li').length).toBe(3);
    expect(text('app-stats-quality-compare')).toContain('+4,8 pt');
    click(button('.panel-band', 'Réceptions'));
    expect(donut().textContent).toContain('52,2 %');
    expect(donut().textContent).toContain('23');
    expect(text('app-stats-quality-compare')).toContain('+2,2 pt');
  });

  it('affiche les collectes par statut, annulées comprises, et leur détail au clic', () => {
    flush(expectRequest({ period: 'season' }));
    const chart = 'app-stats-collectes-chart';
    expect(all(`${chart} .legend-toggle`).map((b) => b.textContent!.trim())).toEqual(['Terminées', 'En cours', 'Planifiées', 'Annulées']);
    expect(text('.panel-note')).toContain('1 collecte annulée');
    expect(text('.mini-stats')).toContain('−5 pt');
    click(all(`${chart} .bar-col`)[1]);
    expect(text(`${chart} .drill`)).toContain('TRN-AAAABBBB');
    expect(text(`${chart} .drill`)).toContain('Annulée');
    expect(text(`${chart} .drill`)).toContain('3,2 t');
  });

  it('trie, filtre, recherche et pagine le classement ; les vergers sans saisie restent en fin', () => {
    flush(expectRequest({ period: 'season' }));
    const rows = () => all('app-stats-orchard-ranking tbody tr');
    expect(rows().length).toBe(10);
    click(button('app-stats-orchard-ranking thead', 'Récolté'));     // tri décroissant
    expect(rows()[0].textContent).toContain('Verger 01');
    click(button('app-stats-orchard-ranking thead', 'Récolté'));     // tri croissant : non renseignés toujours en fin
    expect(rows()[0].textContent).toContain('Verger 07');
    click(button('app-stats-orchard-ranking .seg-control', 'Sans activité'));
    expect(rows().length).toBe(5);
    expect(rows()[0].textContent).toContain('—');
  });

  it('exporte un rapport sans quantité pressée', () => {
    flush(expectRequest({ period: 'season' }));
    const blobs: Blob[] = [];
    spyOn(URL, 'createObjectURL').and.callFake((blob: Blob | MediaSource) => { blobs.push(blob as Blob); return 'blob:test'; });
    spyOn(HTMLAnchorElement.prototype, 'click');
    button('.header-actions', 'Exporter le rapport').click();
    return blobs[0].text().then((report) => {
      ['Production récoltée (t);40', 'Quantité collectée (t);38,5', 'Collecté (t)', 'Capacité disponible déclarée', 'Annulées', 'Insights']
        .forEach((part) => expect(report).toContain(part));
      expect(report.toLowerCase()).not.toContain('pressé');
    });
  });

  it('affiche une erreur explicite puis réessaie', () => {
    expectRequest({ period: 'season' }).flush({ error: 'Période inconnue' }, { status: 422, statusText: 'KO' });
    fixture.detectChanges();
    expect(text('.state-panel')).toContain('Période inconnue');
    click(button('.state-panel', 'Réessayer'));
    flush(expectRequest({ period: 'season' }));
    expect(all('.kpi-row .kpi').length).toBe(5);
  });

  it('affiche des états vides sans graphique inventé', () => {
    const empty = stats();
    empty.activity = empty.activity.map((p) => ({ ...p, harvestedTonnes: null, collectedTonnes: null, receivedTonnes: 0, completedCollectes: 0 }));
    empty.orchards = { ...empty.orchards, ranking: [], totalTonnes: null, orchardsWithHarvest: 0 };
    empty.quality = { ...empty.quality, totalLots: 0, previousTotalLots: 0, items: [], trend: empty.quality.trend.map((p) => ({ ...p, lots: 0, receivedTonnes: 0 })) };
    empty.pressoirs = { ...empty.pressoirs, items: [] };
    empty.collectes = { ...empty.collectes, buckets: empty.collectes.buckets.map((b) => ({ ...b, completed: 0, inProgress: 0, planned: 0, cancelled: 0 })) };
    empty.insights = [];
    flush(expectRequest({ period: 'season' }), empty);
    expect(text('app-stats-activity-chart')).toContain('Aucune activité enregistrée');
    expect(host.textContent).toContain('Aucune quantité récoltée saisie');
    expect(host.textContent).toContain('Aucune réception qualifiée');
    expect(text('app-stats-pressoirs')).toContain('Aucun pressoir à comparer');
    expect(text('app-stats-collectes-chart')).toContain('Aucune collecte sur la période');
    expect(text('app-stats-orchard-ranking')).toContain('Aucun verger à classer');
    expect(host.textContent).toContain('Aucun signal particulier');
  });

  it('ne produit aucune erreur console', () => {
    flush(expectRequest({ period: 'season' }));
    expect(consoleError).not.toHaveBeenCalled();
  });
});
