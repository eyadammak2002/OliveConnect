import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, TestRequest, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { AdminStats, Kpi, OrchardRank } from '../../models/admin-stats.model';
import { KpiCard, RequestsStats, UserStats } from '../../models/user-stats.model';
import { StatisticsPage } from './statistics-page';

const API = 'http://localhost:8080/api/stats/me';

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
  const point = (from: string, to: string, h: number | null, _unused: number | null, r: number, n: number, ph: number | null, _unusedPrevious: number | null) =>
    ({ from, to, harvestedTonnes: h, receivedTonnes: r, completedCollectes: n, previousHarvestedTonnes: ph,
      previousReceivedTonnes: r ? r - 1 : 0, previousCompletedCollectes: n ? n - 1 : 0 });
  return {
    period: { type: 'SEASON', from: '2026-09-01', to: '2026-11-30', previousFrom: '2025-09-01', previousTo: '2025-11-30',
      granularity: 'WEEK', generatedAt: '2026-11-30T10:00:00Z', dataUpdatedAt: '2026-11-30T09:15:00Z' },
    filters: { millId: null, mills: [{ id: 'm-1', name: 'Huilerie Sahel', active: true }, { id: 'm-2', name: 'Pressoir Agareb', active: true }] },
    kpis: {
      harvested: kpi(40, 32, 25, [2, 5, null, 12, 12], null, '2 collecte(s) terminée(s) sans quantité récoltée saisie'),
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
      previousCompletionRatePercent: 80, averageDurationMinutes: 135, measuredDurations: 10, harvestedTonnes: 40, completedWithoutQuantity: 2,
      buckets: [
        { from: '2026-09-01', to: '2026-09-07', completed: 2, inProgress: 0, planned: 1, cancelled: 0 },
        { from: '2026-09-08', to: '2026-09-14', completed: 5, inProgress: 1, planned: 0, cancelled: 1 },
        { from: '2026-09-15', to: '2026-09-21', completed: 4, inProgress: 0, planned: 2, cancelled: 0 },
        { from: '2026-09-22', to: '2026-09-28', completed: 4, inProgress: 1, planned: 0, cancelled: 0 },
        { from: '2026-09-29', to: '2026-10-05', completed: 3, inProgress: 0, planned: 1, cancelled: 0 },
      ],
      items: [
        { tourId: 'aaaabbbb-1', day: '2026-09-09', status: 'COMPLETED', orchardNames: ['Verger 01'], teamLeaderName: 'Sami', pressoirName: 'Huilerie Sahel', harvestedTonnes: 3.2, overdue: false },
        { tourId: 'ccccdddd-2', day: '2026-09-12', status: 'IN_PROGRESS', orchardNames: ['Verger 02', 'Verger 03'], teamLeaderName: null, pressoirName: null, harvestedTonnes: null, overdue: true },
        { tourId: 'gggghhhh-4', day: '2026-09-13', status: 'CANCELLED', orchardNames: ['Verger 05'], teamLeaderName: null, pressoirName: null, harvestedTonnes: null, overdue: false },
        { tourId: 'eeeeffff-3', day: '2026-09-20', status: 'PLANNED', orchardNames: ['Verger 04'], teamLeaderName: null, pressoirName: null, harvestedTonnes: null, overdue: false },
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

/** Demandes de la période (statuts du workflow : en attente, acceptée, planifiée, récolte réalisée). */
function requestsFixture(withFarmer: boolean): RequestsStats {
  return {
    total: 3, previousTotal: 2, variationPercent: 50, pending: 1, urgent: 1, estimatedTonnes: 4.5, scheduledRatePercent: 66.7,
    byStatus: [{ status: 'PENDING', label: 'En attente', count: 1, previousCount: 0 },
      { status: 'APPROVED', label: 'Acceptées, à planifier', count: 1, previousCount: 1 },
      { status: 'COMPLETED', label: 'Récoltes réalisées', count: 1, previousCount: 1 }],
    buckets: [],
    items: [
      { id: 'r-1', submittedOn: '2026-11-20', orchardName: 'Verger 01', farmerName: withFarmer ? 'Agriculteur 1' : null, type: 'URGENT',
        status: 'PENDING', preferredDate: '2026-11-25', estimatedTonnes: 1.5, scheduledDay: null },
      { id: 'r-2', submittedOn: '2026-10-02', orchardName: 'Verger 02', farmerName: withFarmer ? 'Agriculteur 2' : null, type: 'PLANNED',
        status: 'APPROVED', preferredDate: '2026-10-10', estimatedTonnes: 1.5, scheduledDay: null },
    ],
  };
}

/** Réponse administrateur de /api/stats/me, construite comme le serveur (cartes KPI, profil, toutes les sections). */
function asAdmin(a: AdminStats): UserStats {
  const card = (key: string, label: string, unit: KpiCard['unit'], k: Kpi, sub: string | null): KpiCard =>
    ({ key, label, hint: label, unit, value: k.value, total: k.total, previous: k.previous, variation: k.variationPercent,
      sparkline: k.sparkline, coverage: k.coverage, sub, higherIsBetter: true, snapshot: false });
  const receipts = a.pressoirs.items.reduce((sum, p) => sum + p.receipts, 0);
  return {
    scope: { role: 'ADMIN', roleLabel: 'Administrateur', subtitle: 'Pilotez la performance de votre coopérative.', perimeter: 'Toute la coopérative',
      sections: ['activity', 'orchards', 'requests', 'collectes', 'quality', 'pressoirs', 'qualityTrend', 'insights', 'orchardRanking'],
      links: { collectes: '/collection-supervision', pressoirs: '/pressoirs', orchards: '/orchard-map', harvests: '/harvest-monitoring' } },
    period: a.period, filters: a.filters,
    kpis: [
      card('requests', 'Demandes de récolte', 'COUNT', kpi(3, 2, 50, [1, 0, 2]), '1 en attente · 1 acceptée à planifier · 1 récolte réalisée'),
      card('harvested', 'Quantité récoltée', 'TONNES', a.kpis.harvested, `${a.orchards.orchardsWithHarvest} verger(s) avec saisie`),
      card('received', 'Quantité réceptionnée', 'TONNES', a.kpis.received, `${receipts} réceptions`),
      card('collectes', 'Collectes terminées', 'COUNT', a.kpis.collectes,
        a.collectes.completionRatePercent === null ? null : `Taux de réalisation ${String(a.collectes.completionRatePercent).replace('.', ',')} %`),
      card('orchards', 'Vergers actifs', 'COUNT', a.kpis.orchards, null),
    ],
    activitySeries: ['harvested', 'received', 'completed'], activity: a.activity, orchards: a.orchards,
    collectes: a.collectes, quality: a.quality, pressoirs: a.pressoirs, requests: requestsFixture(true), resources: null, receipts: null,
    insights: a.insights,
  };
}

/** Réponse agriculteur : ses vergers, ses demandes, aucune donnée de pressoir ni de collecte entière. */
function farmerStats(): UserStats {
  const admin = asAdmin(stats());
  return {
    ...admin,
    scope: { role: 'FARMER', roleLabel: 'Agriculteur', subtitle: 'Suivez la production de vos vergers.', perimeter: '2 vergers de votre exploitation',
      sections: ['activity', 'orchards', 'collectes', 'requests', 'insights', 'orchardRanking'],
      links: { orchards: '/orchards', harvests: '/orchards', collectes: '/harvest-requests', requests: '/harvest-requests' } },
    filters: null,
    kpis: [admin.kpis[1], admin.kpis[0], admin.kpis[3], admin.kpis[4]],
    activitySeries: ['harvested', 'completed'],
    collectes: { ...admin.collectes!, completedWithoutQuantity: 0,
      items: admin.collectes!.items.map((i) => ({ ...i, teamLeaderName: null, pressoirName: null })) },
    quality: null, pressoirs: null, receipts: null, resources: null,
    requests: requestsFixture(false),
    insights: [{ code: 'REQUESTS_PENDING', severity: 'INFO', title: 'Demandes en attente', message: '1 de vos demandes attend la validation.', value: '1', link: '/harvest-requests' }],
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
  const flush = (req: TestRequest, body: AdminStats | UserStats = stats()) => {
    req.flush('scope' in body ? body : asAdmin(body));
    fixture.detectChanges();
  };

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

  it('affiche des KPI conformes au workflow : demandes, récolté et réceptionné distincts, jamais de « collecté »', () => {
    expect(all('.kpi.skeleton').length).toBe(5);
    flush(expectRequest({ period: 'season' }));

    const labels = all('.kpi-row .kpi h2').map((h) => h.textContent!.trim());
    expect(labels).toEqual(['Demandes de récolte', 'Quantité récoltée', 'Quantité réceptionnée', 'Collectes terminées', 'Vergers actifs']);
    const values = all('.kpi-row .kpi-value').map((v) => v.textContent!.replace(/\s+/g, ''));
    expect(values).toEqual(['3', '40t', '35,5t', '18/24', '8/13']);
    const kpis = all('.kpi-row .kpi').map((k) => k.textContent!.replace(/\s+/g, ' '));
    expect(kpis[0]).toContain('1 acceptée à planifier');       // une demande acceptée n'est pas une récolte
    expect(kpis[1]).toContain('+25 %');
    expect(kpis[1]).toContain('sans quantité récoltée saisie'); // complétude signalée
    expect(kpis[2]).toContain('Non comparable');              // pas de période précédente : pas de % inventé
    expect(kpis[3]).toContain('Taux de réalisation 75 %');
    expect(host.textContent!.toLowerCase()).not.toContain('collecté');
    expect(host.textContent!.toLowerCase()).not.toMatch(/press[ée]e?s?\b(?! ?:)/);
    expect(host.textContent).not.toContain('Pressé');
  });

  it('affiche « Non renseignée » plutôt qu’un zéro quand la donnée est absente', () => {
    const body = stats();
    body.kpis.harvested = kpi(null, 32, null, [null, null, null, null, null]);
    flush(expectRequest({ period: 'season' }), body);
    expect(all('.kpi-row .kpi-value')[1].textContent).toContain('Non renseignée');
    expect(all('.kpi-row .trend')[1].textContent).toContain('Non comparable');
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

  it('trace le récolté et le réceptionné avec ruptures, et les collectes terminées sur un axe distinct', () => {
    flush(expectRequest({ period: 'season' }));
    const chart = 'app-stats-activity-chart';
    // Totaux de la vue = somme des points du graphique (intervalle non renseigné exclu, jamais compté à 0).
    expect(all(`${chart} .legend-toggle`).map((b) => b.textContent!.replace(/\s+/g, '')))
      .toEqual(['Récolté31t', 'Réceptionné35,5t', 'Collectesterminées18', 'Périodeprécédente']);
    expect(all(`${chart} .activity .plot path.line:not(.previous)`).length).toBe(2);
    // Récolté sans donnée le 15 sept. : tracé interrompu (deux segments « M »), jamais un zéro.
    const harvested = all(`${chart} .activity .plot path.line:not(.previous)`)[0].getAttribute('d')!;
    expect(harvested.match(/M/g)!.length).toBe(2);
    expect(all(`${chart} .xy-chart.count .seg`).length).toBe(5);
    expect(text(`${chart}`)).toContain('Collectes terminées (nombre)');
    click(button(`${chart} .legend-toggles`, 'Collectes terminées'));
    expect(host.querySelector(`${chart} .xy-chart.count`)).toBeNull();
    click(button(`${chart} .legend-toggles`, 'Réceptionné'));
    expect(all(`${chart} .activity .plot path.line:not(.previous)`).length).toBe(1);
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
    const donut = () => all('app-stats-donut').at(2)!;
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
      ['Quantité récoltée (t);40', 'Quantité réceptionnée (t);35,5', 'Récolté (t)', 'Réceptionné (t)', 'Récoltes réalisées',
        'Capacité disponible déclarée', 'Annulées', 'Insights']
        .forEach((part) => expect(report).toContain(part));
      expect(report.toLowerCase()).not.toContain('pressé');
      expect(report.toLowerCase()).not.toContain('collecté');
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

  it('n’affiche plus le périmètre comme en cours de chargement après un refus', () => {
    expectRequest({ period: 'season' }).flush(null, { status: 403, statusText: 'Forbidden' });
    fixture.detectChanges();
    expect(text('.state-panel')).toContain('Votre profil ne permet pas d’accéder à cette fonctionnalité.');
    expect(text('.stats-title p')).toBe('');
  });

  it('affiche des états vides sans graphique inventé', () => {
    const empty = stats();
    empty.activity = empty.activity.map((p) => ({ ...p, harvestedTonnes: null, receivedTonnes: 0, completedCollectes: 0 }));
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

  it('limite la page d’un agriculteur à son périmètre, sans pressoir ni quantité de collecte', () => {
    flush(expectRequest({ period: 'season' }), farmerStats());
    expect(text('.stats-title p')).toContain('production de vos vergers');
    expect(text('.period-info')).toContain('Agriculteur');
    expect(all('.kpi-row .kpi h2').map((h) => h.textContent!.trim()))
      .toEqual(['Quantité récoltée', 'Demandes de récolte', 'Collectes terminées', 'Vergers actifs']);
    expect(host.querySelector('.mill-filter')).toBeNull();
    expect(host.querySelector('app-stats-pressoirs')).toBeNull();
    expect(host.querySelector('app-stats-quality-trend')).toBeNull();
    expect(all('app-stats-activity-chart .legend-toggle').map((b) => b.textContent!.replace(/\s+/g, '')))
      .toEqual(['Récolté31t', 'Collectesterminées18', 'Périodeprécédente']);
    expect(text('.mini-stats')).toContain('Quantité récoltée');
    click(all('app-stats-collectes-chart .bar-col')[1]);
    expect(text('app-stats-collectes-chart .drill thead')).not.toContain('Chef d’équipe');
    expect(text('app-stats-collectes-chart .drill thead')).not.toContain('Pressoir');
    expect(text('app-stats-collectes-chart .drill thead')).toContain('Quantité récoltée');   // sa propre quantité
    expect(text('app-stats-table')).toContain('Verger 01');
    expect(text('app-stats-table')).toContain('À traiter');
    expect(text('app-stats-table thead')).not.toContain('Agriculteur');
    expect(all('a[href="/harvest-monitoring"], a[href="/collection-supervision"], a[href="/pressoirs"]').length).toBe(0);
  });

  it('affiche les ressources du responsable logistique comme un état actuel', () => {
    const admin = asAdmin(stats());
    const body: UserStats = {
      ...admin,
      scope: { role: 'LOGISTICS_MANAGER', roleLabel: 'Responsable logistique', subtitle: 'Ressources', perimeter: 'Ressources logistiques',
        sections: ['activity', 'collectes', 'resources', 'insights'], links: { collectes: '/tours', resources: '/resources/workers' } },
      filters: null, orchards: null, quality: null, pressoirs: null, activitySeries: ['harvested', 'completed'],
      kpis: [{ key: 'resources', label: 'Ressources logistiques', hint: '', unit: 'COUNT', value: 3, total: null, previous: null, variation: null,
        sparkline: [], coverage: null, sub: '2 disponibles actuellement', higherIsBetter: null, snapshot: true }],
      resources: { total: 3, available: 2, inTour: 0, maintenance: 1, unavailable: 0, lowStock: 1, usedInPeriod: 1, previousUsedInPeriod: null,
        categories: [{ category: 'TRACTOR', label: 'Tracteurs', total: 2, available: 1, inTour: 0, maintenance: 1, unavailable: 0, usedInPeriod: 1, assignments: 2, utilisationPercent: 50 },
          { category: 'BENNE', label: 'Bennes', total: 1, available: 1, inTour: 0, maintenance: 0, unavailable: 0, usedInPeriod: 0, assignments: 0, utilisationPercent: 0 }],
        usage: [{ id: 'x', name: 'TR-1', category: 'TRACTOR', status: 'AVAILABLE', collectes: 2, completedCollectes: 1, previousCollectes: 0, lastUsedDay: '2026-11-10' }] },
    };
    flush(expectRequest({ period: 'season' }), body);
    expect(all('.kpi-row .trend')[0].textContent).toContain('État actuel');
    expect(text('.analytics-grid')).toContain('Répartition des ressources');
    expect(text('.analytics-grid')).toContain('TR-1');
    expect(host.querySelector('a[href="/resources/tractors"]')).not.toBeNull();
    expect(host.querySelector('app-stats-orchard-ranking')).toBeNull();
  });

  it('ne produit aucune erreur console', () => {
    flush(expectRequest({ period: 'season' }));
    expect(consoleError).not.toHaveBeenCalled();
  });
});
