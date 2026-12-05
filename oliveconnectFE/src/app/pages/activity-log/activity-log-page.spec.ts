import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, TestRequest, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { ActivityLog } from '../../models/activity-log.model';
import { ActivityLogPage } from './activity-log-page';

const API = 'http://localhost:8080/api/admin/activity-log';

function log(overrides: Partial<ActivityLog> = {}): ActivityLog {
  return {
    period: { key: '7d', from: '2026-11-25', to: '2026-12-01', previousFrom: '2026-11-18', previousTo: '2026-11-24', granularity: 'DAY',
      truncated: false, generatedAt: '2026-12-01T10:00:00Z' },
    kpis: { total: 12, previousTotal: 8, totalVariation: 50, activeUsers: 3, previousActiveUsers: 3, activeUsersVariation: 0,
      important: 2, previousImportant: null, importantVariation: null, lastActivityAt: new Date().toISOString(),
      lastActivityTitle: 'Demande acceptée', lastActivityActor: 'Sami' },
    timeline: ['25', '26', '27', '28', '29', '30'].map((d, i) => ({ from: `2026-11-${d}`, to: `2026-11-${d}`, count: i, important: 0 }))
      .concat([{ from: '2026-12-01', to: '2026-12-01', count: 6, important: 2 }]),
    categories: [{ key: 'REQUESTS', label: 'Demandes de récolte', count: 8, percent: 66.7 }, { key: 'ACCOUNTS', label: 'Comptes et accès', count: 4, percent: 33.3 }],
    topUsers: [{ actorId: 'u1', name: 'Sami Trabelsi', role: 'COLLECTION_MANAGER', count: 8, sharePercent: 66.7 }],
    events: {
      items: [{ eventId: 'e1', createdAt: '2026-12-01T09:00:00Z', category: 'ACCOUNTS', categoryLabel: 'Comptes et accès', eventType: 'ACCOUNT_ROLE_CHANGED',
        title: 'Rôle modifié', description: 'Rôle de « Mouna » : Agriculteur → Chef d’équipe.', actorId: 'u2', actorName: 'Admin', actorRole: 'ADMIN',
        entityType: 'USER', entityId: 'x1', referenceId: 'x1', oldStatus: 'FARMER', newStatus: 'TEAM_LEADER', important: true, metadata: { role: 'TEAM_LEADER' } }],
      total: 12, page: 0, size: 10,
    },
    filters: { categories: [{ value: 'REQUESTS', label: 'Demandes de récolte', count: 8 }], users: [{ value: 'u1', label: 'Sami Trabelsi', count: 8 }],
      roles: [{ value: 'ADMIN', label: 'Administrateur', count: 4 }] },
    ...overrides,
  };
}

describe('ActivityLogPage', () => {
  let fixture: ComponentFixture<ActivityLogPage>;
  let http: HttpTestingController;
  let host: HTMLElement;
  const text = (s: string) => (host.querySelector(s)?.textContent ?? '').replace(/\s+/g, ' ').trim();
  const expectRequest = (params: Record<string, string>): TestRequest => {
    const req = http.expectOne((r) => r.url === API);
    Object.entries(params).forEach(([k, v]) => expect(req.request.params.get(k)).withContext(k).toBe(v));
    return req;
  };
  const flush = (req: TestRequest, body = log()) => { req.flush(body); fixture.detectChanges(); };

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [ActivityLogPage],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    }).compileComponents();
    fixture = TestBed.createComponent(ActivityLogPage);
    host = fixture.nativeElement;
    http = TestBed.inject(HttpTestingController);
    fixture.detectChanges();
  });

  afterEach(() => http.verify());

  it('affiche les indicateurs réels du journal, sans tendance inventée', () => {
    expect(host.querySelectorAll('.kpi.skeleton').length).toBe(4);
    flush(expectRequest({ period: '7d', page: '0', size: '10' }));
    const kpis = Array.from(host.querySelectorAll('.log-kpi')).map((k) => k.textContent!.replace(/\s+/g, ' '));
    expect(kpis[0]).toContain('Activités totales');
    expect(kpis[0]).toContain('12');
    expect(kpis[0]).toContain('+50 %');
    expect(kpis[2]).toContain('—');                       // pas de période comparable : pas de %
    expect(kpis[3]).toContain('Dernière activité');
    expect(text('.top-users')).toContain('Sami Trabelsi');
    expect(text('.log-table')).toContain('Rôle modifié');
  });

  it('applique les filtres et la période en rechargeant les données', () => {
    flush(expectRequest({ period: '7d' }));
    const select = host.querySelectorAll<HTMLSelectElement>('.log-filters select')[0];
    select.value = 'REQUESTS';
    select.dispatchEvent(new Event('change'));
    flush(expectRequest({ category: 'REQUESTS', page: '0' }));
    expect(text('.active-filters')).toContain('Demandes de récolte');
    const thirty = Array.from(host.querySelectorAll<HTMLButtonElement>('.seg button')).find((b) => b.textContent!.trim() === '30j')!;
    thirty.click();
    flush(expectRequest({ period: '30d', category: 'REQUESTS' }));
    host.querySelector<HTMLButtonElement>('.active-filters .link-btn')!.click();
    const reset = expectRequest({ period: '30d' });
    expect(reset.request.params.has('category')).toBeFalse();
    flush(reset);
  });

  it('ouvre le détail d’une activité sans donnée sensible', () => {
    flush(expectRequest({ period: '7d' }));
    host.querySelector<HTMLTableRowElement>('.log-table tbody tr')!.click();
    fixture.detectChanges();
    expect(text('.drawer h2')).toBe('Rôle modifié');
    expect(text('.drawer')).toContain('Agriculteur → Chef d’équipe');
    expect(text('.drawer')).toContain('e1');
    expect(text('.drawer').toLowerCase()).not.toContain('password');
  });

  it('gère l’état vide et l’erreur', () => {
    flush(expectRequest({ period: '7d' }), log({ categories: [], topUsers: [], events: { items: [], total: 0, page: 0, size: 10 },
      timeline: log().timeline.map((p) => ({ ...p, count: 0, important: 0 })) }));
    expect(host.textContent).toContain('Aucune activité sur la période');
    expect(host.textContent).toContain('Aucun utilisateur actif');
    fixture.componentInstance.load();
    expectRequest({ period: '7d' }).flush({ error: 'Période inconnue' }, { status: 422, statusText: 'KO' });
    fixture.detectChanges();
    expect(text('.state-panel')).toContain('Période inconnue');
  });
});
