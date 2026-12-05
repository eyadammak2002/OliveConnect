import { TranslatePipe, LocaleNumberPipe, LocaleDatePipe } from '../../i18n/i18n.pipes';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { enumLabel, translate } from '../../i18n/i18n.service';
import { HttpErrorResponse } from '@angular/common/http';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { finalize } from 'rxjs';
import { HeaderSearchService } from '../../services/header-search.service';
import { UserService } from '../../services/user.service';
import { RegistrationRequest, Role, User } from '../../models/user.model';

type RoleFilter = 'ALL' | Role;
type StatusFilter = 'ALL' | 'ACTIVE' | 'PENDING';
type CreationMode = 'INVITE' | 'CREATE';

@Component({
  selector: 'app-users-page',
  imports: [TranslatePipe, LocaleNumberPipe, LocaleDatePipe, ReactiveFormsModule],
  templateUrl: './users-page.html',
  styleUrl: './users-page.css',
})
export class UsersPage implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly userService = inject(UserService);
  private readonly headerSearch = inject(HeaderSearchService);

  readonly pageSize = 6;
  readonly roles: Role[] = [
    'FARMER',
    'COLLECTION_MANAGER',
    'TEAM_LEADER',
    'LOGISTICS_MANAGER',
    'MILL_MANAGER',
    'ADMIN',
  ];
  readonly roleFilters: { value: RoleFilter; label: string }[] = [
    { value: 'ALL', get label() { return translate('users.f.allRoles'); } },
    { value: 'ADMIN', get label() { return translate('users.f.admins'); } },
    { value: 'FARMER', get label() { return translate('users.f.farmers'); } },
    { value: 'COLLECTION_MANAGER', get label() { return translate('users.f.collection'); } },
    { value: 'TEAM_LEADER', get label() { return translate('users.f.leaders'); } },
    { value: 'LOGISTICS_MANAGER', get label() { return translate('users.f.logistics'); } },
    { value: 'MILL_MANAGER', get label() { return translate('users.f.mill'); } },
  ];
  readonly statusFilters: { value: StatusFilter; label: string }[] = [
    { value: 'ALL', get label() { return translate('users.f.allStatuses'); } },
    { value: 'ACTIVE', get label() { return translate('users.f.active'); } },
    { value: 'PENDING', get label() { return translate('users.f.pending'); } },
  ];
  /** Ordre et couleurs de la légende « Répartition par rôle ». */
  private readonly roleSegments: { label: string; roles: string[]; color: string }[] = [
    { get label() { return translate('adminDash.seg.farmers'); }, roles: ['FARMER'], color: '#1f8a3b' },
    { get label() { return translate('adminDash.seg.managers'); }, roles: ['COLLECTION_MANAGER'], color: '#3b82f6' },
    { get label() { return translate('adminDash.seg.leaders'); }, roles: ['TEAM_LEADER'], color: '#f5a524' },
    { get label() { return translate('adminDash.seg.logistics'); }, roles: ['LOGISTICS_MANAGER'], color: '#9b51e0' },
    { get label() { return translate('users.seg.mills'); }, roles: ['MILL_MANAGER'], color: '#2bb3a3' },
    { get label() { return translate('adminDash.seg.others'); }, roles: ['ADMIN'], color: '#9aa3ad' },
  ];

  readonly users = signal<User[]>([]);
  readonly registrationRequests = signal<RegistrationRequest[]>([]);
  readonly loading = signal(true);
  readonly requestsLoading = signal(true);
  readonly available = signal(false);
  readonly requestsAvailable = signal(false);
  readonly modalOpen = signal(false);
  readonly creationMode = signal<CreationMode>('INVITE');
  readonly selectedUser = signal<User | null>(null);
  readonly error = signal('');
  readonly success = signal('');
  readonly submitInProgress = signal(false);
  readonly approvalInProgress = signal(new Set<string>());
  readonly editingId = signal<string | null>(null);
  readonly roleFilter = signal<RoleFilter>('ALL');
  readonly statusFilter = signal<StatusFilter>('ALL');
  private readonly requestedPage = signal(1);

  readonly filteredUsers = computed(() => {
    const filter = this.roleFilter();
    const query = this.headerSearch.query().trim().toLocaleLowerCase('fr');
    return this.users().filter((user) => {
      const status = this.statusFilter();
      const matchesRole = filter === 'ALL' || user.role === filter;
      const matchesStatus = status === 'ALL' || (status === 'ACTIVE' ? user.enabled === true : user.enabled === false);
      const matchesQuery = !query
        || [user.fullName, user.email, this.roleLabel(user.role)]
          .some((value) => value.toLocaleLowerCase('fr').includes(query));
      return matchesRole && matchesStatus && matchesQuery;
    });
  });
  readonly totalRoles = computed(() => new Set(this.users().map((user) => user.role)).size);
  readonly totalPages = computed(() => Math.max(1, Math.ceil(this.filteredUsers().length / this.pageSize)));
  readonly currentPage = computed(() => Math.min(this.requestedPage(), this.totalPages()));
  /** Pagination compacte : 1 2 3 … 21 (null = points de suspension). */
  readonly pages = computed<(number | null)[]>(() => {
    const total = this.totalPages();
    const current = this.currentPage();
    if (total <= 5) return Array.from({ length: total }, (_, index) => index + 1);
    const start = Math.min(Math.max(1, current - 1), total - 3);
    const window = [start, start + 1, start + 2];
    const pages: (number | null)[] = [];
    if (start > 1) pages.push(1);
    if (start > 2) pages.push(null);
    pages.push(...window);
    if (start + 2 < total - 1) pages.push(null);
    pages.push(total);
    return pages;
  });
  readonly statusKnown = computed(() => this.users().some((user) => typeof user.enabled === 'boolean'));
  readonly activeCount = computed(() => this.users().filter((user) => user.enabled === true).length);
  readonly pendingCount = computed(() => this.users().filter((user) => user.enabled === false).length);
  readonly activePercent = computed(() => this.users().length
    ? Math.round(this.activeCount() / this.users().length * 100) : 0);
  /** Évolution sur 30 jours : comptes créés récemment / comptes existants avant. */
  readonly totalTrend = computed(() => this.trend(this.users()));
  readonly activeTrend = computed(() => this.trend(this.users().filter((user) => user.enabled === true)));
  readonly totalSpark = computed(() => this.sparkline(this.users()));
  readonly roleSpark = computed(() => this.sparkline(this.users(), true));
  readonly activeSpark = computed(() => this.sparkline(this.users().filter((user) => user.enabled === true)));
  readonly pendingSpark = computed(() => this.sparkline(this.users().filter((user) => user.enabled === false)));
  /** Comptes créés sur chacun des 7 derniers jours. */
  readonly weekBars = computed(() => {
    const today = new Date();
    today.setHours(0, 0, 0, 0);
    const counts = Array.from({ length: 7 }, (_, index) => {
      const start = new Date(today);
      start.setDate(start.getDate() - 6 + index);
      const end = new Date(start);
      end.setDate(end.getDate() + 1);
      return this.users().filter((user) => {
        const created = new Date(user.createdAt);
        return created >= start && created < end;
      }).length;
    });
    const max = Math.max(1, ...counts);
    return counts.map((count) => ({ count, height: 18 + count / max * 82 }));
  });
  readonly weekCount = computed(() => this.weekBars().reduce((sum, bar) => sum + bar.count, 0));
  /** Dates des événements connus : comptes créés + demandes d’adhésion reçues. */
  private readonly activityDates = computed(() => [
    ...this.users().map((user) => user.createdAt),
    ...this.registrationRequests().map((request) => request.requestedAt),
  ].filter((date) => !!date));
  readonly todayActivity = computed(() => {
    const start = new Date();
    start.setHours(0, 0, 0, 0);
    return this.activityDates().filter((date) => new Date(date) >= start).length;
  });
  readonly activitySpark = computed(() => this.sparkline(
    this.activityDates().map((date) => ({ createdAt: date } as User))));
  readonly roleDistribution = computed(() => {
    const total = this.users().length;
    let accumulated = 0;
    const segments = this.roleSegments.map((segment) => {
      const count = this.users().filter((user) => segment.roles.includes(user.role)).length;
      const from = accumulated;
      accumulated += total ? count / total * 100 : 0;
      return { ...segment, count, percent: total ? Math.round(count / total * 100) : 0, from, to: accumulated };
    });
    const background = total
      ? `conic-gradient(${segments.map((item) => `${item.color} ${item.from}% ${item.to}%`).join(', ')})`
      : 'conic-gradient(#edf1ec 0% 100%)';
    return { total, segments, background };
  });
  readonly topRole = computed(() => {
    const counts = new Map<string, number>();
    this.users().forEach((user) => counts.set(user.role, (counts.get(user.role) ?? 0) + 1));
    const [role, count] = [...counts.entries()].sort((a, b) => b[1] - a[1])[0] ?? ['', 0];
    return {
      label: role ? this.roleShortLabel(role) : '—',
      percent: this.users().length ? Math.round(count / this.users().length * 100) : 0,
    };
  });
  readonly pageUsers = computed(() => {
    const start = (this.currentPage() - 1) * this.pageSize;
    return this.filteredUsers().slice(start, start + this.pageSize);
  });
  readonly rangeStart = computed(() => this.filteredUsers().length
    ? (this.currentPage() - 1) * this.pageSize + 1 : 0);
  readonly rangeEnd = computed(() => Math.min(this.currentPage() * this.pageSize, this.filteredUsers().length));

  readonly form = this.fb.nonNullable.group({
    email: ['', [Validators.required, Validators.email]],
    fullName: ['', [Validators.required, Validators.maxLength(150)]],
    role: ['FARMER' as Role, Validators.required],
    password: [''],
  });

  ngOnInit(): void {
    this.loadUsers();
    this.loadRegistrationRequests();
  }

  loadUsers(): void {
    this.loading.set(true);
    this.available.set(false);
    this.userService.findAll().subscribe({
      next: (users) => {
        this.users.set(users);
        this.available.set(true);
        this.loading.set(false);
      },
      error: (error: HttpErrorResponse) => {
        this.loading.set(false);
        this.reportError(error);
      },
    });
  }

  loadRegistrationRequests(): void {
    this.requestsLoading.set(true);
    this.requestsAvailable.set(false);
    this.userService.findPendingRegistrationRequests().subscribe({
      next: (requests) => {
        this.registrationRequests.set(requests);
        this.requestsAvailable.set(true);
        this.requestsLoading.set(false);
      },
      error: (error: HttpErrorResponse) => {
        this.requestsLoading.set(false);
        this.reportError(error);
      },
    });
  }

  openCreateModal(): void {
    this.editingId.set(null);
    this.creationMode.set('INVITE');
    this.form.reset({ email: '', fullName: '', role: 'FARMER', password: '' });
    this.form.controls.email.enable();
    this.updatePasswordValidation();
    this.modalOpen.set(true);
    this.error.set('');
    this.success.set('');
  }

  setCreationMode(mode: CreationMode): void {
    this.creationMode.set(mode);
    this.updatePasswordValidation();
  }

  closeModal(): void {
    if (this.submitInProgress()) return;
    this.modalOpen.set(false);
    this.editingId.set(null);
    this.form.controls.email.enable();
    this.form.reset({ email: '', fullName: '', role: 'FARMER', password: '' });
  }

  submit(): void {
    if (this.form.invalid || this.submitInProgress()) {
      this.form.markAllAsTouched();
      return;
    }

    const { email, fullName, role, password } = this.form.getRawValue();
    const id = this.editingId();
    const request$ = id
      ? this.userService.update(id, { fullName: fullName.trim(), role })
      : this.creationMode() === 'CREATE'
        ? this.userService.create({ email: email.trim(), fullName: fullName.trim(), role, password })
        : this.userService.invite({ email: email.trim(), fullName: fullName.trim(), role });

    this.error.set('');
    this.success.set('');
    this.submitInProgress.set(true);
    request$.pipe(finalize(() => this.submitInProgress.set(false))).subscribe({
      next: () => {
        this.success.set(id
          ? 'users.msg.updated'
          : this.creationMode() === 'CREATE'
            ? 'users.msg.created'
            : 'users.msg.invited');
        this.modalOpen.set(false);
        this.editingId.set(null);
        this.form.controls.email.enable();
        this.form.reset({ email: '', fullName: '', role: 'FARMER', password: '' });
        this.loadUsers();
      },
      error: (error: HttpErrorResponse) => this.reportError(error),
    });
  }

  edit(user: User): void {
    this.openCreateModal();
    this.editingId.set(user.id);
    this.creationMode.set('INVITE');
    this.form.controls.email.disable();
    const role = this.roles.find((candidate) => candidate === user.role) ?? 'FARMER';
    this.form.patchValue({ email: user.email, fullName: user.fullName, role });
  }

  view(user: User): void {
    this.userService.findById(user.id).subscribe({
      next: (freshUser) => this.selectedUser.set(freshUser),
      error: (error: HttpErrorResponse) => this.reportError(error),
    });
  }

  closeDetails(): void {
    this.selectedUser.set(null);
  }

  setRoleFilter(filter: RoleFilter): void {
    this.roleFilter.set(filter);
    this.requestedPage.set(1);
  }

  setStatusFilter(filter: StatusFilter): void {
    this.statusFilter.set(filter);
    this.requestedPage.set(1);
  }

  setSearch(value: string): void {
    this.headerSearch.query.set(value);
    this.requestedPage.set(1);
  }

  searchQuery(): string {
    return this.headerSearch.query();
  }

  scrollToRequests(): void {
    document.getElementById('requests')?.scrollIntoView({ behavior: 'smooth', block: 'start' });
  }

  goToPage(page: number): void {
    this.requestedPage.set(Math.min(Math.max(1, page), this.totalPages()));
  }

  approveRegistration(request: RegistrationRequest): void {
    if (this.approvalInProgress().has(request.email)) return;
    this.approvalInProgress.update((emails) => new Set(emails).add(request.email));
    this.userService.approveRegistration(request.email)
      .pipe(finalize(() => this.approvalInProgress.update((emails) => {
        const next = new Set(emails);
        next.delete(request.email);
        return next;
      })))
      .subscribe({
        next: () => {
          this.success.set(translate('users.msg.approved').replace('{name}', request.fullName));
          this.loadUsers();
          this.loadRegistrationRequests();
        },
        error: (error: HttpErrorResponse) => this.reportError(error),
      });
  }

  rejectRegistration(request: RegistrationRequest): void {
    if (!confirm(translate('users.msg.confirmReject', { name: request.fullName }))) return;
    this.userService.rejectRegistration(request.email).subscribe({
      next: () => this.loadRegistrationRequests(),
      error: (error: HttpErrorResponse) => this.reportError(error),
    });
  }

  downloadRegistrationDocument(request: RegistrationRequest): void {
    this.userService.downloadRegistrationDocument(request.email).subscribe({
      next: (response) => {
        if (!response.body) {
          this.error.set('users.msg.emptyDoc');
          return;
        }
        const contentDisposition = response.headers.get('content-disposition') ?? '';
        const filename = contentDisposition.match(/filename="?([^";]+)"?/i)?.[1] ?? 'justificatif';
        const url = URL.createObjectURL(response.body);
        const link = document.createElement('a');
        link.href = url;
        link.download = filename;
        link.click();
        URL.revokeObjectURL(url);
      },
      error: (error: HttpErrorResponse) => this.reportError(error),
    });
  }

  remove(user: User): void {
    if (!confirm(translate('users.msg.confirmDelete', { name: user.fullName }))) return;
    this.userService.delete(user.id).subscribe({
      next: () => {
        this.success.set(translate('users.msg.deleted').replace('{name}', user.fullName));
        this.loadUsers();
      },
      error: (error: HttpErrorResponse) => this.reportError(error),
    });
  }

  initials(name: string): string {
    return name.trim().split(/\s+/).slice(0, 2).map((part) => part.charAt(0)).join('').toUpperCase();
  }

  roleShortLabel(role: string): string {
    return enumLabel('role', role, role);
  }

  roleLabel(role: string): string {
    const label = enumLabel('role', role, role);
    return label !== role ? label : translate('users.roleToFix', { role });
  }

  /** % de comptes créés sur les 30 derniers jours par rapport aux comptes antérieurs. */
  private trend(users: User[]): number | null {
    const limit = Date.now() - 30 * 86400000;
    const before = users.filter((user) => new Date(user.createdAt).getTime() < limit).length;
    const recent = users.length - before;
    if (!before) return recent ? 100 : null;
    return Math.round(recent / before * 100);
  }

  /** Courbe cumulée (8 dernières semaines) pour les mini-graphiques des cartes. */
  private sparkline(users: User[], distinctRoles = false): { line: string; area: string } {
    const now = Date.now();
    const values = Array.from({ length: 8 }, (_, index) => {
      const limit = now - (7 - index) * 7 * 86400000;
      const subset = users.filter((user) => new Date(user.createdAt).getTime() <= limit);
      return distinctRoles ? new Set(subset.map((user) => user.role)).size : subset.length;
    });
    const min = Math.min(...values);
    const max = Math.max(...values);
    const points = values.map((value, index) => {
      const x = index * (120 / 7);
      const y = max === min ? 30 : 40 - (value - min) / (max - min) * 32;
      return `${x.toFixed(1)} ${y.toFixed(1)}`;
    });
    const line = `M ${points.join(' L ')}`;
    return { line, area: `${line} L 120 48 L 0 48 Z` };
  }

  private updatePasswordValidation(): void {
    const password = this.form.controls.password;
    if (!this.editingId() && this.creationMode() === 'CREATE') {
      password.setValidators([Validators.required, Validators.minLength(8)]);
    } else {
      password.clearValidators();
      password.reset('');
    }
    password.updateValueAndValidity();
  }

  private reportError(error: HttpErrorResponse): void {
    if (error.status === 0) {
      this.error.set('common.errors.unreachable');
      return;
    }
    if (error.status === 409) {
      this.error.set('users.msg.emailUsed');
      return;
    }
    const body = error.error;
    this.error.set(body && typeof body === 'object'
      ? Object.values(body).join(' | ')
      : 'common.errors.generic');
  }
}
