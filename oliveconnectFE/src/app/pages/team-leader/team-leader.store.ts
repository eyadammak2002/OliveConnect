import { Injectable, computed, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { AuthService } from '../../services/auth.service';
import { TourService } from '../../services/tour.service';
import { Tour } from '../../models/tour.model';
import { buildDemoDataset } from './demo/demo-data';
import {
  AlertFormValue,
  CrewMember,
  DataSource,
  FieldAlert,
  FieldOrchard,
  FieldTour,
  FieldTourStatus,
  HarvestFormValue,
  HarvestOperation,
  OrchardStatus,
  TOUR_TRANSITIONS,
  TeamLeaderDataset,
  TlNotification,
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

const STORAGE_KEY = 'oliveconnect.teamleader.demo.v1';
const sameDay = (iso: string, ref = new Date()): boolean => new Date(iso).toDateString() === ref.toDateString();
const sleep = (ms: number): Promise<void> => new Promise((r) => setTimeout(r, ms));

/**
 * Etat unique de l'espace Chef d'équipe.
 * - source "demo" : jeu de données fictif (demo/demo-data.ts), persisté en localStorage.
 * - source "api"  : tournées réelles du chef d'équipe (GET /api/tours/my).
 */
@Injectable({ providedIn: 'root' })
export class TeamLeaderStore {
  private readonly auth = inject(AuthService);
  private readonly tourApi = inject(TourService);
  private toastSeq = 0;
  private initialized = false;

  readonly source = signal<DataSource>('demo');
  readonly loading = signal(true);
  readonly busy = signal(false);
  readonly loadError = signal<string | null>(null);

  readonly orchards = signal<FieldOrchard[]>([]);
  readonly tours = signal<FieldTour[]>([]);
  readonly crew = signal<CrewMember[]>([]);
  readonly alerts = signal<FieldAlert[]>([]);
  readonly operations = signal<HarvestOperation[]>([]);
  readonly notifications = signal<TlNotification[]>([]);
  readonly collectionPoints = signal<TeamLeaderDataset['collectionPoints']>([]);

  readonly search = signal('');
  readonly toasts = signal<Toast[]>([]);
  readonly confirmRequest = signal<ConfirmRequest | null>(null);
  readonly harvestModal = signal<{ orchardId?: string } | null>(null);
  readonly alertModal = signal<{ orchardId?: string } | null>(null);
  readonly alertDetailId = signal<string | null>(null);
  readonly tourDetailId = signal<string | null>(null);
  readonly absenceModalId = signal<string | null>(null);

  readonly leaderName = computed(() => this.auth.currentUser()?.fullName ?? 'Chef d’équipe');
  readonly unreadCount = computed(() => this.notifications().filter((n) => !n.read).length);

  /** Tournée du jour : en cours > prévue aujourd'hui > prochaine à venir > dernière. */
  readonly todayTour = computed<FieldTour | null>(() => {
    const tours = this.tours();
    const open = tours.filter((t) => t.status !== 'COMPLETED');
    const running = open.find((t) => t.status === 'IN_PROGRESS' || t.status === 'SUSPENDED' || t.status === 'INCIDENT');
    if (running) return running;
    const today = open.find((t) => sameDay(t.startsAt));
    if (today) return today;
    const upcoming = [...open].sort((a, b) => a.startsAt.localeCompare(b.startsAt))[0];
    return upcoming ?? [...tours].sort((a, b) => b.startsAt.localeCompare(a.startsAt))[0] ?? null;
  });

  readonly stats = computed(() => {
    const tours = this.tours();
    const orchards = this.orchards();
    const ops = this.operations();
    const todayKg = ops.filter((o) => sameDay(o.at)).reduce((s, o) => s + o.quantityKg, 0);
    const yesterday = new Date();
    yesterday.setDate(yesterday.getDate() - 1);
    const yesterdayKg = ops.filter((o) => sameDay(o.at, yesterday)).reduce((s, o) => s + o.quantityKg, 0);
    const target = this.todayTour()?.dailyTargetKg ?? 0;
    const delta = yesterdayKg > 0 ? Math.round(((todayKg - yesterdayKg) / yesterdayKg) * 100) : null;
    return {
      assigned: tours.length,
      pending: tours.filter((t) => t.status === 'PENDING').length,
      active: tours.filter((t) => t.status === 'IN_PROGRESS').length,
      harvestedOrchards: orchards.filter((o) => o.status === 'HARVESTED').length,
      totalOrchards: orchards.length,
      totalKg: orchards.reduce((s, o) => s + o.harvestedKg, 0),
      estimatedKg: orchards.reduce((s, o) => s + o.estimatedKg, 0),
      todayKg,
      yesterdayKg,
      deltaPct: delta,
      dailyTargetKg: target,
      dailyProgress: target > 0 ? Math.round((todayKg / target) * 100) : 0,
    };
  });

  /* ---------------------------------------------------------------- chargement */

  init(): void {
    if (this.initialized) return;
    this.initialized = true;
    void this.load('demo');
  }

  async load(source: DataSource): Promise<void> {
    this.source.set(source);
    this.loading.set(true);
    this.loadError.set(null);
    await sleep(500);
    if (source === 'demo') {
      this.apply(this.readDemo());
    } else {
      try {
        const tours = await firstValueFrom(this.tourApi.findMine());
        this.apply(this.mapApi(tours));
      } catch {
        this.loadError.set('Impossible de charger les tournées depuis l’API. Retour aux données de démonstration.');
        this.source.set('demo');
        this.apply(this.readDemo());
      }
    }
    this.loading.set(false);
  }

  async resetDemo(): Promise<void> {
    localStorage.removeItem(STORAGE_KEY);
    await this.load('demo');
    this.toast('success', 'Données de démonstration réinitialisées.');
  }

  private readDemo(): TeamLeaderDataset {
    try {
      const raw = localStorage.getItem(STORAGE_KEY);
      if (raw) return JSON.parse(raw) as TeamLeaderDataset;
    } catch { /* jeu corrompu : on repart du jeu initial */ }
    return buildDemoDataset(this.leaderName());
  }

  private apply(d: TeamLeaderDataset): void {
    this.orchards.set(d.orchards);
    this.tours.set(d.tours);
    this.crew.set(d.crew);
    this.alerts.set(d.alerts);
    this.operations.set(d.operations);
    this.notifications.set(d.notifications);
    this.collectionPoints.set(d.collectionPoints);
  }

  private persist(): void {
    if (this.source() !== 'demo') return;
    const snapshot: TeamLeaderDataset = {
      orchards: this.orchards(), tours: this.tours(), crew: this.crew(), alerts: this.alerts(),
      operations: this.operations(), notifications: this.notifications(), collectionPoints: this.collectionPoints(),
    };
    localStorage.setItem(STORAGE_KEY, JSON.stringify(snapshot));
  }

  /** Transforme les tournées réelles (API) vers le modèle de l'espace terrain. */
  private mapApi(tours: Tour[]): TeamLeaderDataset {
    const orchards: FieldOrchard[] = [];
    const fieldTours: FieldTour[] = [];
    for (const t of tours.filter((x) => x.status !== 'CANCELLED')) {
      const status: FieldTourStatus = t.status === 'PLANNED' ? 'PENDING' : t.status === 'IN_PROGRESS' ? 'IN_PROGRESS' : 'COMPLETED';
      const total = t.harvestRequests.reduce((s, r) => s + r.estimatedQuantityKg, 0);
      for (const r of t.harvestRequests) {
        const share = total > 0 ? r.estimatedQuantityKg / total : 0;
        const harvested = status === 'COMPLETED' ? Math.round((t.harvestedQuantityKg ?? 0) * share) : 0;
        orchards.push({
          id: r.orchardId, name: r.orchardName, farmer: r.farmerName, location: '—', areaHa: 0, variety: '—',
          maturity: 'Non renseignée', estimatedKg: r.estimatedQuantityKg, harvestedKg: harvested,
          status: status === 'COMPLETED' ? 'HARVESTED' : status === 'IN_PROGRESS' ? 'IN_PROGRESS' : 'TO_HARVEST',
          tourId: t.id, lat: 0, lng: 0,
        });
      }
      fieldTours.push({
        id: t.id, reference: `TRN-${t.id.slice(0, 8).toUpperCase()}`, startsAt: t.scheduledDate.length <= 10 ? `${t.scheduledDate}T07:30:00` : t.scheduledDate,
        orchardIds: t.harvestRequests.map((r) => r.orchardId), status, dailyTargetKg: total, assignedTo: t.teamLeaderName,
      });
    }
    return { orchards, tours: fieldTours, crew: [], alerts: [], operations: [], notifications: [], collectionPoints: [] };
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

  private async withBusy<T>(work: () => Promise<T> | T): Promise<T> {
    this.busy.set(true);
    try {
      await sleep(400);
      return await work();
    } finally {
      this.busy.set(false);
    }
  }

  private pushNotification(kind: TlNotification['kind'], title: string, message: string): void {
    const n: TlNotification = { id: crypto.randomUUID(), kind, title, message, at: new Date().toISOString(), read: false };
    this.notifications.update((l) => [n, ...l]);
  }

  /* ---------------------------------------------------------------- sélecteurs */

  orchardsOf(tourId: string): FieldOrchard[] {
    return this.orchards().filter((o) => o.tourId === tourId);
  }

  tourOf(id: string): FieldTour | undefined {
    return this.tours().find((t) => t.id === id);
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
    const orchards = this.orchardsOf(tourId);

    if (action === 'start' && this.tours().some((t) => t.id !== tourId && t.status === 'IN_PROGRESS')) {
      this.toast('error', 'Une autre tournée est déjà en cours. Terminez-la ou suspendez-la d’abord.');
      return false;
    }
    if (action === 'complete') {
      const untouched = orchards.filter((o) => o.status === 'TO_HARVEST');
      if (untouched.length) {
        this.toast('error', `Impossible de terminer : ${untouched.length} verger(s) n’ont pas encore été récoltés (${untouched.map((o) => o.name).join(', ')}).`);
        return false;
      }
    }
    const labels: Record<TourAction, { title: string; msg: string; ok: string; danger?: boolean } | null> = {
      start: null,
      pause: { title: 'Mettre la tournée en pause ?', msg: `La tournée ${tour.reference} sera suspendue ; aucune récolte ne pourra être enregistrée jusqu’à la reprise.`, ok: 'Mettre en pause' },
      resume: null,
      complete: { title: 'Terminer la tournée ?', msg: `${tour.reference} sera clôturée avec ${this.tourHarvestedKg(tourId).toLocaleString('fr-FR')} kg récoltés. Cette action est définitive.`, ok: 'Terminer la tournée', danger: true },
    };
    const c = labels[action];
    if (c && !(await this.confirm({ title: c.title, message: c.msg, confirmLabel: c.ok, tone: c.danger ? 'danger' : 'primary' }))) return false;

    try {
      await this.withBusy(async () => {
        if (this.source() === 'api') {
          if (action === 'start') await firstValueFrom(this.tourApi.start(tourId));
          if (action === 'complete') await firstValueFrom(this.tourApi.complete(tourId, this.tourHarvestedKg(tourId), null));
        }
      });
    } catch {
      this.toast('error', 'Le serveur a refusé l’opération. Réessayez ou contactez le responsable de collecte.');
      return false;
    }
    const to = TOUR_TRANSITIONS[action].to;
    this.tours.update((l) => l.map((t) => (t.id === tourId ? { ...t, status: to } : t)));
    this.persist();
    const done: Record<TourAction, string> = {
      start: 'Tournée démarrée. Vous pouvez enregistrer les récoltes.',
      pause: 'Tournée mise en pause.',
      resume: 'Tournée reprise.',
      complete: 'Tournée terminée. Bravo à l’équipe !',
    };
    this.toast('success', done[action]);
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
      else if (tour.status !== 'IN_PROGRESS') errors.push(`La tournée ${tour.reference} doit être démarrée (statut actuel : ${tour.status === 'PENDING' ? 'en attente' : tour.status === 'SUSPENDED' ? 'suspendue' : tour.status === 'COMPLETED' ? 'terminée' : 'problème signalé'}).`);
    }
    if (f.quantityKg === undefined || f.quantityKg === null || (f.quantityKg as unknown) === '') errors.push('Saisissez la quantité récoltée en kg.');
    else if (!Number.isFinite(qty)) errors.push('La quantité doit être un nombre.');
    else if (qty < 0) errors.push('La quantité ne peut pas être négative.');
    else if (qty === 0) errors.push('La quantité doit être supérieure à 0 kg.');
    if (!Number.isInteger(Number(f.workers)) || Number(f.workers) < 1) errors.push('Indiquez au moins 1 ouvrier (nombre entier).');
    if (!f.at) errors.push('La date et l’heure sont obligatoires.');
    else if (new Date(f.at).getTime() > Date.now() + 5 * 60_000) errors.push('La date de l’opération ne peut pas être dans le futur.');

    if (orchard && valid && est > 0) {
      if (newTotalKg > est * 2) errors.push(`Incohérence : le total (${newTotalKg.toLocaleString('fr-FR')} kg) dépasse le double de l’estimation (${est.toLocaleString('fr-FR')} kg). Vérifiez la saisie.`);
      else if (newTotalKg > est * 1.15) warnings.push(`Le total (${newTotalKg.toLocaleString('fr-FR')} kg) dépasse l’estimation de ${Math.round((newTotalKg / est - 1) * 100)} %.`);
      if (qty > est * 0.6 && base === 0) warnings.push('Cette seule opération représente plus de 60 % de l’estimation du verger.');
    }
    if (orchard && valid && f.statusAfter === 'HARVESTED' && est > 0 && newTotalKg < est * 0.8) {
      errors.push(`« Récolté » exige au moins 80 % de l’estimation (${Math.round(est * 0.8).toLocaleString('fr-FR')} kg) ; actuellement ${newProgress} %. Choisissez « Récolté partiellement ».`);
    }
    if (orchard && valid && f.statusAfter === 'PARTIAL' && est > 0 && newTotalKg >= est) warnings.push('La quantité estimée est atteinte : le verger peut être marqué « Récolté ».');
    return { errors, warnings, newTotalKg, newProgress };
  }

  async recordHarvest(f: HarvestFormValue): Promise<boolean> {
    const ev = this.evaluateHarvest(f);
    if (ev.errors.length) {
      this.toast('error', ev.errors[0]);
      return false;
    }
    const orchard = this.orchardById(f.orchardId)!;
    const tour = this.tourOf(orchard.tourId)!;
    const op: HarvestOperation = {
      id: crypto.randomUUID(), at: new Date(f.at).toISOString(), tourId: tour.id, tourRef: tour.reference,
      orchardId: orchard.id, orchardName: orchard.name, quantityKg: Number(f.quantityKg), workers: Number(f.workers),
      equipment: f.equipment, observations: f.observations.trim(), statusAfter: f.statusAfter, author: this.leaderName(),
    };
    await this.withBusy(() => {
      this.orchards.update((l) => l.map((o) => (o.id === orchard.id ? { ...o, harvestedKg: ev.newTotalKg, status: f.statusAfter } : o)));
      this.operations.update((l) => [op, ...l]);
      if (this.source() === 'demo') {
        this.pushNotification('receipt', 'Récolte enregistrée', `${op.quantityKg.toLocaleString('fr-FR')} kg (${orchard.name}) transmis au responsable de collecte. Réception en attente de confirmation.`);
      }
      this.persist();
    });
    this.toast('success', `Récolte enregistrée : ${op.quantityKg.toLocaleString('fr-FR')} kg — ${orchard.name} (${ev.newProgress} %).`);
    return true;
  }

  /* ---------------------------------------------------------------- alertes */

  async createAlert(f: AlertFormValue): Promise<boolean> {
    if (!f.orchardId || f.description.trim().length < 10) {
      this.toast('error', 'Choisissez un verger et décrivez le problème (10 caractères minimum).');
      return false;
    }
    const orchard = this.orchardById(f.orchardId)!;
    await this.withBusy(() => {
      const alert: FieldAlert = {
        id: crypto.randomUUID(), type: f.type, orchardId: f.orchardId, at: new Date().toISOString(),
        description: f.description.trim(), priority: f.priority, state: 'Nouvelle',
      };
      this.alerts.update((l) => [alert, ...l]);
      if (f.flagOrchard) {
        this.orchards.update((l) => l.map((o) => (o.id === f.orchardId && o.status !== 'HARVESTED' ? { ...o, status: 'INCIDENT' as OrchardStatus } : o)));
        this.tours.update((l) => l.map((t) => (t.id === orchard.tourId && t.status === 'IN_PROGRESS' ? { ...t, status: 'INCIDENT' as FieldTourStatus } : t)));
      }
      this.pushNotification('alert', 'Nouvelle alerte terrain', `« ${f.type} » signalée sur ${orchard.name}.`);
      this.persist();
    });
    this.toast('success', 'Alerte enregistrée. Vous pouvez la transmettre au responsable de collecte.');
    return true;
  }

  async forwardAlert(id: string): Promise<void> {
    const alert = this.alerts().find((a) => a.id === id);
    if (!alert || alert.state !== 'Nouvelle') return;
    const ok = await this.confirm({
      title: 'Transmettre au responsable de collecte ?',
      message: 'L’incident sera envoyé au responsable de collecte qui assurera son traitement.',
      confirmLabel: 'Transmettre', tone: 'primary',
    });
    if (!ok) return;
    await this.withBusy(() => {
      this.alerts.update((l) => l.map((a) => (a.id === id ? { ...a, state: 'Transmise' } : a)));
      this.persist();
    });
    this.toast('success', 'Incident transmis au responsable de collecte.');
  }

  /* ---------------------------------------------------------------- équipe */

  async reportAbsence(workerId: string, reason: string, forward: boolean): Promise<boolean> {
    const w = this.crew().find((c) => c.id === workerId);
    if (!w) return false;
    if (reason.trim().length < 5) {
      this.toast('error', 'Précisez le motif (5 caractères minimum).');
      return false;
    }
    await this.withBusy(() => {
      this.crew.update((l) => l.map((c) => (c.id === workerId ? { ...c, presence: 'ABSENT', issue: reason.trim(), hoursWorked: 0 } : c)));
      if (forward) {
        const orchardId = this.orchardsOf(w.tourId)[0]?.id ?? '';
        const alert: FieldAlert = {
          id: crypto.randomUUID(), type: 'Manque de main-d’œuvre', orchardId, at: new Date().toISOString(),
          description: `Absence de ${w.firstName} ${w.lastName} : ${reason.trim()}`, priority: 'Moyenne', state: 'Transmise',
        };
        this.alerts.update((l) => [alert, ...l]);
      }
      this.persist();
    });
    this.toast('success', `Absence de ${w.firstName} ${w.lastName} enregistrée.`);
    return true;
  }

  async markPresent(workerId: string): Promise<void> {
    this.crew.update((l) => l.map((c) => (c.id === workerId ? { ...c, presence: 'PRESENT', issue: undefined } : c)));
    this.persist();
    this.toast('info', 'Présence confirmée.');
  }

  /* ---------------------------------------------------------------- notifications */

  markNotificationRead(id: string): void {
    this.notifications.update((l) => l.map((n) => (n.id === id ? { ...n, read: true } : n)));
    this.persist();
  }

  markAllNotificationsRead(): void {
    this.notifications.update((l) => l.map((n) => ({ ...n, read: true })));
    this.persist();
  }

  /* ---------------------------------------------------------------- export */

  exportOperationsCsv(rows: HarvestOperation[]): void {
    const head = ['Date', 'Heure', 'Tournée', 'Verger', 'Quantité (kg)', 'Ouvriers', 'Équipements', 'Statut après', 'Observations', 'Auteur'];
    const esc = (v: string | number) => `"${String(v).replace(/"/g, '""')}"`;
    const lines = rows.map((r) => {
      const d = new Date(r.at);
      return [d.toLocaleDateString('fr-FR'), d.toLocaleTimeString('fr-FR', { hour: '2-digit', minute: '2-digit' }), r.tourRef, r.orchardName,
        r.quantityKg, r.workers, r.equipment.join(' / '), r.statusAfter, r.observations, r.author].map(esc).join(';');
    });
    const blob = new Blob(['﻿' + [head.map(esc).join(';'), ...lines].join('\r\n')], { type: 'text/csv;charset=utf-8' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `historique-operations-${new Date().toISOString().slice(0, 10)}.csv`;
    a.click();
    URL.revokeObjectURL(url);
    this.toast('success', `${rows.length} opération(s) exportée(s) en CSV.`);
  }
}
