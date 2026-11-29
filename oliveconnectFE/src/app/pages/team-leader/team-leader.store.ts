import { Injectable, computed, inject, signal } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { firstValueFrom } from 'rxjs';
import { AuthService } from '../../services/auth.service';
import { TourService } from '../../services/tour.service';
import { OrchardMapService } from '../../services/orchard-map.service';
import { NotificationsService } from '../../services/notifications.service';
import { Tour, TourStop } from '../../models/tour.model';
import { OrchardMapItem } from '../../models/orchard-map.model';
import { MaturityStatus } from '../../models/orchard.model';
import {
  AlertFormValue,
  FieldAlert,
  FieldOrchard,
  FieldTour,
  FieldTourStatus,
  HarvestFormValue,
  HarvestRecord,
  Maturity,
  OrchardStatus,
  ResourceKind,
  TOUR_TRANSITIONS,
  TourAction,
} from './team-leader.model';

export interface Toast { id: number; tone: 'success' | 'error' | 'info' | 'warning'; text: string; }
export interface ConfirmRequest {
  title: string;
  message: string;
  confirmLabel: string;
  tone: 'primary' | 'danger';
  resolve: (ok: boolean) => void;
}
export interface HarvestEvaluation {
  errors: string[];
  warnings: string[];
  newTotalKg: number;
  newProgress: number;
}

const sameDay = (iso: string, ref = new Date()): boolean => new Date(iso).toDateString() === ref.toDateString();
const MATURITY: Record<MaturityStatus, Maturity> = {
  UNKNOWN: 'Non renseignée', NOT_READY: 'Faible', OPTIMAL: 'Optimale', URGENT: 'Avancée',
};

/**
 * État de l'espace Chef d'équipe, alimenté uniquement par l'API :
 * tournées (GET /api/tours/my), vergers (GET /api/orchards/map) et notifications.
 * Chaque action (démarrer, enregistrer une récolte, signaler un incident, terminer) est
 * envoyée au backend, puis l'état est mis à jour à partir de sa réponse.
 */
@Injectable({ providedIn: 'root' })
export class TeamLeaderStore {
  private readonly auth = inject(AuthService);
  private readonly tourApi = inject(TourService);
  private readonly orchardMapApi = inject(OrchardMapService);
  private readonly notificationsApi = inject(NotificationsService);
  private toastSeq = 0;
  private initialized = false;
  private orchardIndex = new Map<string, OrchardMapItem>();

  readonly loading = signal(true);
  readonly busy = signal(false);
  readonly loadError = signal<string | null>(null);

  /** Tournées brutes de l'API (source de vérité). */
  private readonly apiTours = signal<Tour[]>([]);

  readonly tours = computed<FieldTour[]>(() => this.apiTours().map((t) => this.toFieldTour(t)));
  readonly orchards = computed<FieldOrchard[]>(() => this.apiTours().flatMap((t) => this.toFieldOrchards(t)));

  /** Incidents transmis par ce chef d'équipe (copie reçue en notification). */
  readonly alerts = computed<FieldAlert[]>(() =>
    this.notificationsApi.items()
      .filter((n) => n.type === 'FIELD_INCIDENT_SENT')
      .map((n) => ({
        id: n.id,
        type: n.title.replace(/^Incident terrain\s*:\s*/, ''),
        message: n.message,
        at: n.createdAt,
        tourId: n.referenceId,
      })));

  /** Quantités enregistrées par verger, du plus récent au plus ancien. */
  readonly records = computed<HarvestRecord[]>(() =>
    this.orchards()
      .filter((o) => o.harvestedKg > 0)
      .map((o) => {
        const tour = this.tourOf(o.tourId);
        return {
          id: o.id, at: tour?.updatedAt ?? tour?.startsAt ?? '', tourId: o.tourId, tourRef: tour?.reference ?? '',
          orchardName: o.name, farmer: o.farmer, quantityKg: o.harvestedKg, estimatedKg: o.estimatedKg, status: o.status,
        };
      })
      .sort((a, b) => b.at.localeCompare(a.at)));

  readonly search = signal('');
  readonly toasts = signal<Toast[]>([]);
  readonly confirmRequest = signal<ConfirmRequest | null>(null);
  readonly harvestModal = signal<{ orchardId?: string } | null>(null);
  readonly alertModal = signal<{ orchardId?: string; tourId?: string } | null>(null);
  readonly tourDetailId = signal<string | null>(null);

  readonly leaderName = computed(() => this.auth.currentUser()?.fullName ?? 'Chef d’équipe');
  readonly notifications = this.notificationsApi.items;
  readonly unreadCount = this.notificationsApi.unreadCount;

  /** Tournée du jour : en cours > prévue aujourd'hui > prochaine à venir > dernière terminée. */
  readonly todayTour = computed<FieldTour | null>(() => {
    const tours = this.tours();
    const open = tours.filter((t) => t.status !== 'COMPLETED');
    const running = open.find((t) => t.status === 'IN_PROGRESS');
    if (running) return running;
    const today = open.find((t) => sameDay(t.startsAt));
    if (today) return today;
    const upcoming = [...open].sort((a, b) => a.startsAt.localeCompare(b.startsAt))[0];
    return upcoming ?? [...tours].sort((a, b) => b.startsAt.localeCompare(a.startsAt))[0] ?? null;
  });

  readonly stats = computed(() => {
    const tours = this.tours();
    const orchards = this.orchards();
    const today = this.todayTour();
    const todayOrchards = today ? this.orchardsOf(today.id) : [];
    const todayKg = todayOrchards.reduce((s, o) => s + o.harvestedKg, 0);
    const target = today?.dailyTargetKg ?? 0;
    return {
      assigned: tours.length,
      pending: tours.filter((t) => t.status === 'PENDING').length,
      active: tours.filter((t) => t.status === 'IN_PROGRESS').length,
      harvestedOrchards: orchards.filter((o) => o.status === 'HARVESTED').length,
      totalOrchards: orchards.length,
      totalKg: orchards.reduce((s, o) => s + o.harvestedKg, 0),
      estimatedKg: orchards.reduce((s, o) => s + o.estimatedKg, 0),
      todayKg,
      dailyTargetKg: target,
      dailyProgress: target > 0 ? Math.min(100, Math.round((todayKg / target) * 100)) : 0,
    };
  });

  /* ---------------------------------------------------------------- chargement */

  init(): void {
    if (this.initialized) return;
    this.initialized = true;
    void this.load();
  }

  async load(): Promise<void> {
    this.loading.set(true);
    this.loadError.set(null);
    try {
      const [tours, orchards] = await Promise.all([
        firstValueFrom(this.tourApi.findMine()),
        // Les détails des vergers sont facultatifs : la page reste utilisable sans eux.
        firstValueFrom(this.orchardMapApi.findAll()).catch(() => [] as OrchardMapItem[]),
      ]);
      this.orchardIndex = new Map(orchards.map((o) => [o.id, o]));
      this.apiTours.set(tours.filter((t) => t.status !== 'CANCELLED'));
      this.notificationsApi.loadHistory().subscribe({ error: () => undefined });
    } catch {
      this.loadError.set('Impossible de charger vos tournées. Vérifiez votre connexion puis réessayez.');
      this.apiTours.set([]);
    }
    this.loading.set(false);
  }

  /** Remplace une tournée par la version renvoyée par l'API. */
  private replaceTour(updated: Tour): void {
    this.apiTours.update((list) => list.map((t) => (t.id === updated.id ? updated : t)));
  }

  /* ---------------------------------------------------------------- conversion API -> écran */

  private toFieldTour(t: Tour): FieldTour {
    const stops = this.stopsOf(t);
    return {
      id: t.id,
      reference: `TRN-${t.id.slice(0, 8).toUpperCase()}`,
      startsAt: t.scheduledDate,
      updatedAt: t.updatedAt ?? t.scheduledDate,
      orchardIds: stops.map((s) => s.requestId),
      status: this.tourStatus(t),
      dailyTargetKg: stops.reduce((s, x) => s + (x.estimatedQuantity ?? 0), 0),
      closedKg: t.harvestedQuantityKg,
      pressoirName: t.pressoirName,
      resources: (t.assignedResources ?? []).map((r) => ({
        id: r.resourceId, name: r.nameOrMatricule ?? '—', kind: r.category as ResourceKind,
      })),
      notes: t.notes,
    };
  }

  private toFieldOrchards(t: Tour): FieldOrchard[] {
    const tourStatus = this.tourStatus(t);
    const stops = this.stopsOf(t);
    const totalEstimated = stops.reduce((s, x) => s + (x.estimatedQuantity ?? 0), 0);
    const anyStopRecorded = stops.some((s) => (s.harvestedQuantity ?? 0) > 0);
    return stops.map((stop) => {
      const map = this.orchardIndex.get(stop.orchardId);
      const estimated = stop.estimatedQuantity ?? 0;
      let harvested = stop.harvestedQuantity ?? 0;
      // Anciennes tournées clôturées sans saisie par verger : répartition du total déclaré.
      if (tourStatus === 'COMPLETED' && !anyStopRecorded && t.harvestedQuantityKg && totalEstimated > 0) {
        harvested = Math.round(t.harvestedQuantityKg * (estimated / totalEstimated));
      }
      return {
        id: stop.requestId,
        orchardId: stop.orchardId,
        name: stop.orchardName ?? map?.orchardName ?? 'Verger',
        farmer: stop.farmerName ?? map?.farmerName ?? '—',
        areaHa: map?.area ?? null,
        variety: map?.oliveVarieties || '—',
        maturity: map ? MATURITY[map.maturityStatus] ?? 'Non renseignée' : 'Non renseignée',
        estimatedKg: estimated,
        harvestedKg: harvested,
        status: this.stopStatus(tourStatus, stop, harvested),
        tourId: t.id,
        lat: stop.latitude ?? map?.latitude ?? 0,
        lng: stop.longitude ?? map?.longitude ?? 0,
      };
    });
  }

  /** Étapes de la tournée ; à défaut (anciennes tournées), reconstruites depuis les demandes. */
  private stopsOf(t: Tour): TourStop[] {
    if (t.stops?.length) return [...t.stops].sort((a, b) => (a.stopOrder ?? 0) - (b.stopOrder ?? 0));
    return (t.harvestRequests ?? []).map((r, i) => ({
      requestId: r.id, orchardId: r.orchardId, orchardName: r.orchardName, farmerName: r.farmerName,
      latitude: null, longitude: null, estimatedQuantity: r.estimatedQuantityKg, harvestedQuantity: null,
      status: r.status, stopOrder: i,
    }));
  }

  private tourStatus(t: Tour): FieldTourStatus {
    return t.status === 'PLANNED' ? 'PENDING' : t.status === 'IN_PROGRESS' ? 'IN_PROGRESS' : 'COMPLETED';
  }

  private stopStatus(tour: FieldTourStatus, stop: TourStop, harvested: number): OrchardStatus {
    if (tour === 'COMPLETED' || stop.status === 'COMPLETED') return 'HARVESTED';
    if (harvested > 0) return 'PARTIAL';
    return tour === 'IN_PROGRESS' ? 'IN_PROGRESS' : 'TO_HARVEST';
  }

  /* ---------------------------------------------------------------- UI helpers */

  toast(tone: Toast['tone'], text: string): void {
    const id = ++this.toastSeq;
    this.toasts.update((l) => [...l, { id, tone, text }]);
    setTimeout(() => this.dismissToast(id), 4500);
  }

  dismissToast(id: number): void {
    this.toasts.update((l) => l.filter((t) => t.id !== id));
  }

  confirm(opts: Omit<ConfirmRequest, 'resolve'>): Promise<boolean> {
    return new Promise((resolve) => this.confirmRequest.set({ ...opts, resolve }));
  }

  answerConfirm(ok: boolean): void {
    const req = this.confirmRequest();
    this.confirmRequest.set(null);
    req?.resolve(ok);
  }

  private async withBusy<T>(work: () => Promise<T>): Promise<T> {
    this.busy.set(true);
    try {
      return await work();
    } finally {
      this.busy.set(false);
    }
  }

  private apiMessage(error: unknown, fallback: string): string {
    if (error instanceof HttpErrorResponse) {
      const body = error.error as { message?: string; error?: string } | string | null;
      if (typeof body === 'string' && body.trim()) return body;
      if (body && typeof body === 'object') return body.message || body.error || fallback;
    }
    return fallback;
  }

  markAllNotificationsRead(): void {
    this.notificationsApi.markAllRead().subscribe({ error: () => this.toast('error', 'Impossible de marquer les notifications comme lues.') });
  }

  /* ---------------------------------------------------------------- sélecteurs */

  orchardsOf(tourId: string): FieldOrchard[] {
    return this.orchards().filter((o) => o.tourId === tourId);
  }

  tourOf(id: string | null | undefined): FieldTour | undefined {
    return id ? this.tours().find((t) => t.id === id) : undefined;
  }

  orchardById(id: string): FieldOrchard | undefined {
    return this.orchards().find((o) => o.id === id);
  }

  tourHarvestedKg(tourId: string): number {
    return this.orchardsOf(tourId).reduce((s, o) => s + o.harvestedKg, 0);
  }

  canDo(tour: FieldTour, action: TourAction): boolean {
    return TOUR_TRANSITIONS[action].from.includes(tour.status);
  }

  /* ---------------------------------------------------------------- tournées */

  async tourAction(tourId: string, action: TourAction): Promise<boolean> {
    const tour = this.tourOf(tourId);
    if (!tour) return false;
    if (!this.canDo(tour, action)) {
      this.toast('error', 'Cette action n’est pas possible dans l’état actuel de la tournée.');
      return false;
    }
    if (action === 'start' && this.tours().some((t) => t.id !== tourId && t.status === 'IN_PROGRESS')) {
      this.toast('error', 'Une autre tournée est déjà en cours. Terminez-la d’abord.');
      return false;
    }
    const harvested = this.tourHarvestedKg(tourId);
    if (action === 'complete') {
      const untouched = this.orchardsOf(tourId).filter((o) => o.harvestedKg === 0);
      if (untouched.length) {
        this.toast('error', `Impossible de terminer : aucune quantité saisie pour ${untouched.map((o) => o.name).join(', ')}.`);
        return false;
      }
      const ok = await this.confirm({
        title: 'Terminer la tournée ?',
        message: `${tour.reference} sera clôturée avec ${harvested.toLocaleString('fr-FR')} kg récoltés. Cette action est définitive.`,
        confirmLabel: 'Terminer la tournée', tone: 'danger',
      });
      if (!ok) return false;
    }
    try {
      const updated = await this.withBusy(() => firstValueFrom(
        action === 'start' ? this.tourApi.start(tourId) : this.tourApi.complete(tourId, harvested, null)));
      this.replaceTour(updated);
    } catch (error) {
      this.toast('error', this.apiMessage(error, 'Le serveur a refusé l’opération. Réessayez ou contactez le responsable de collecte.'));
      return false;
    }
    this.toast('success', action === 'start'
      ? 'Tournée démarrée. Vous pouvez enregistrer les récoltes.'
      : 'Tournée terminée et transmise au responsable de collecte.');
    return true;
  }

  /* ---------------------------------------------------------------- récolte */

  evaluateHarvest(f: Partial<HarvestFormValue>): HarvestEvaluation {
    const errors: string[] = [];
    const warnings: string[] = [];
    const orchard = f.orchardId ? this.orchardById(f.orchardId) : undefined;
    const qty = Number(f.quantityKg);
    const base = orchard?.harvestedKg ?? 0;
    const valid = Number.isFinite(qty) && qty > 0;
    const newTotalKg = base + (valid ? qty : 0);
    const est = orchard?.estimatedKg ?? 0;
    const newProgress = est > 0 ? Math.min(100, Math.round((newTotalKg / est) * 100)) : 0;

    if (!orchard) errors.push('Sélectionnez un verger.');
    else {
      const tour = this.tourOf(orchard.tourId);
      if (!tour) errors.push('Ce verger n’appartient à aucune de vos tournées.');
      else if (tour.status !== 'IN_PROGRESS') errors.push(`La tournée ${tour.reference} doit être démarrée pour enregistrer une récolte.`);
    }
    if (f.quantityKg === undefined || f.quantityKg === null || (f.quantityKg as unknown) === '') errors.push('Saisissez la quantité récoltée en kg.');
    else if (!Number.isFinite(qty)) errors.push('La quantité doit être un nombre.');
    else if (qty <= 0) errors.push('La quantité doit être supérieure à 0 kg.');
    else if (!Number.isInteger(qty)) errors.push('Saisissez la quantité en kilogrammes entiers.');

    if (orchard && valid && est > 0) {
      if (newTotalKg > est * 2) errors.push(`Incohérence : le total (${newTotalKg.toLocaleString('fr-FR')} kg) dépasse le double de l’estimation (${est.toLocaleString('fr-FR')} kg). Vérifiez la saisie.`);
      else if (newTotalKg > est * 1.15) warnings.push(`Le total (${newTotalKg.toLocaleString('fr-FR')} kg) dépasse l’estimation de ${Math.round((newTotalKg / est - 1) * 100)} %.`);
    }
    if (orchard && valid && f.statusAfter === 'PARTIAL' && est > 0 && newTotalKg >= est) {
      warnings.push('La quantité estimée est atteinte : vous pouvez marquer le verger comme « Récolté ».');
    }
    return { errors, warnings, newTotalKg, newProgress };
  }

  async recordHarvest(f: HarvestFormValue): Promise<boolean> {
    const ev = this.evaluateHarvest(f);
    if (ev.errors.length) {
      this.toast('error', ev.errors[0]);
      return false;
    }
    const orchard = this.orchardById(f.orchardId)!;
    try {
      const updated = await this.withBusy(() => firstValueFrom(
        this.tourApi.recordStopHarvest(orchard.tourId, orchard.id, ev.newTotalKg, f.statusAfter === 'HARVESTED')));
      this.replaceTour(updated);
    } catch (error) {
      this.toast('error', this.apiMessage(error, 'La récolte n’a pas pu être enregistrée.'));
      return false;
    }
    this.toast('success', `Récolte enregistrée : ${Number(f.quantityKg).toLocaleString('fr-FR')} kg — ${orchard.name} (${ev.newProgress} %).`);
    return true;
  }

  /* ---------------------------------------------------------------- incidents */

  async createAlert(f: AlertFormValue): Promise<boolean> {
    if (!f.tourId) {
      this.toast('error', 'Choisissez la tournée concernée.');
      return false;
    }
    if (f.description.trim().length < 10) {
      this.toast('error', 'Décrivez le problème (10 caractères minimum).');
      return false;
    }
    try {
      await this.withBusy(() => firstValueFrom(this.tourApi.reportIncident(f.tourId, {
        type: f.type, requestId: f.orchardId || null, priority: f.priority, description: f.description.trim(),
      })));
      this.notificationsApi.loadHistory().subscribe({ error: () => undefined });
    } catch (error) {
      this.toast('error', this.apiMessage(error, 'L’incident n’a pas pu être transmis.'));
      return false;
    }
    this.toast('success', 'Incident transmis au responsable de collecte.');
    return true;
  }

  /* ---------------------------------------------------------------- export */

  exportRecordsCsv(rows: HarvestRecord[]): void {
    const head = ['Dernière mise à jour', 'Tournée', 'Verger', 'Agriculteur', 'Récolté (kg)', 'Estimé (kg)', 'Statut'];
    const esc = (v: string | number) => `"${String(v).replace(/"/g, '""')}"`;
    const lines = rows.map((r) => [new Date(r.at).toLocaleString('fr-FR'), r.tourRef, r.orchardName, r.farmer,
      r.quantityKg, r.estimatedKg, r.status].map(esc).join(';'));
    const blob = new Blob(['﻿' + [head.map(esc).join(';'), ...lines].join('\r\n')], { type: 'text/csv;charset=utf-8' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `historique-recoltes-${new Date().toISOString().slice(0, 10)}.csv`;
    a.click();
    URL.revokeObjectURL(url);
    this.toast('success', `${rows.length} ligne(s) exportée(s) en CSV.`);
  }
}
