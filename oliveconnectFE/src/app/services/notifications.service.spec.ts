import { Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Router, provideRouter } from '@angular/router';
import { NotificationsService } from './notifications.service';
import { AuthService } from './auth.service';
import { NotificationItem } from '../models/notification.model';

@Component({ template: '' })
class BlankPage {}

/** Redirection au clic : lecture persistée, compteur actualisé, fiche exacte, permission du rôle vérifiée. */
describe('NotificationsService — clic sur une notification', () => {
  let service: NotificationsService;
  let http: HttpTestingController;
  let router: Router;
  const role = signal<string>('MILL_MANAGER');

  const item = (patch: Partial<NotificationItem> = {}): NotificationItem => ({
    id: 'n1', userId: 'u1', title: 'Réception validée', message: '…', type: 'RECEIPT_VALIDATED',
    referenceId: 't1', isRead: false, createdAt: new Date().toISOString(),
    targetRoute: '/pressoirs?tour=t1', entityType: 'RECEIPT', entityId: 'r1', ...patch,
  });

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([
          { path: 'pressoirs', component: BlankPage, data: { roles: ['ADMIN', 'MILL_MANAGER', 'COLLECTION_MANAGER'] } },
          { path: 'harvest-requests', component: BlankPage, data: { roles: ['FARMER', 'COLLECTION_MANAGER'] } },
          { path: 'team-leader', component: BlankPage, data: { roles: ['TEAM_LEADER'] }, children: [{ path: 'tours', component: BlankPage }] },
          { path: 'notifications', component: BlankPage },
        ]),
        { provide: AuthService, useValue: { currentUser: () => ({ role: role() }), token: null } },
      ],
    });
    service = TestBed.inject(NotificationsService);
    http = TestBed.inject(HttpTestingController);
    router = TestBed.inject(Router);
    role.set('MILL_MANAGER');
  });

  afterEach(() => http.verify());

  it('marque la notification comme lue en base, actualise le compteur et ouvre la fiche exacte', () => {
    const navigate = spyOn(router, 'navigateByUrl').and.resolveTo(true);
    service.items.set([item(), item({ id: 'n2' })]);
    service.unreadCount.set(2);

    service.open(item());

    const req = http.expectOne('http://localhost:8080/api/notifications/me/n1/read');
    expect(req.request.method).toBe('PATCH');
    req.flush(1);
    expect(service.unreadCount()).toBe(1);
    expect(service.items().find((n) => n.id === 'n1')?.isRead).toBeTrue();
    expect(navigate).toHaveBeenCalledWith('/pressoirs?tour=t1');
  });

  it("une notification déjà lue s'ouvre sans nouvel appel au serveur", () => {
    const navigate = spyOn(router, 'navigateByUrl').and.resolveTo(true);

    service.open(item({ isRead: true }));

    http.expectNone('http://localhost:8080/api/notifications/me/n1/read');
    expect(navigate).toHaveBeenCalledWith('/pressoirs?tour=t1');
  });

  it('refuse une page non autorisée au rôle et ouvre l’historique à la place', () => {
    const navigate = spyOn(router, 'navigateByUrl').and.resolveTo(true);
    const forbidden = item({ targetRoute: '/harvest-requests', type: 'HARVEST_REQUEST_CREATED' });

    expect(service.linkFor(forbidden)).toBeNull();
    service.open(forbidden);
    http.expectOne('http://localhost:8080/api/notifications/me/n1/read').flush(0);

    expect(navigate).toHaveBeenCalledWith('/notifications');
  });

  it('utilise la route par défaut du type quand le serveur n’en fournit pas (anciennes notifications)', () => {
    expect(service.linkFor(item({ targetRoute: null, type: 'TOUR_PLANNED' }))).toBe('/pressoirs');
  });

  it('accepte les pages enfants protégées par leur parent (espace chef d’équipe)', () => {
    role.set('TEAM_LEADER');
    expect(service.linkFor(item({ targetRoute: '/team-leader/tours', type: 'TOUR_ASSIGNED' }))).toBe('/team-leader/tours');
    expect(service.linkFor(item({ targetRoute: '/pressoirs?tour=t1' }))).toBeNull();
  });
});
