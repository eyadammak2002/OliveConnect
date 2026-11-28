import { Component, OnInit, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { finalize } from 'rxjs';
import { UserService } from '../../services/user.service';
import { RegistrationRequest, Role, User } from '../../models/user.model';

@Component({
  selector: 'app-users-page',
  imports: [ReactiveFormsModule, DatePipe],
  templateUrl: './users-page.html',
  styleUrl: './users-page.css',
})
export class UsersPage implements OnInit {
  private fb = inject(FormBuilder);
  private userService = inject(UserService);

  roles: Role[] = [
    'ADMIN',
    'FARMER',
    'COLLECTION_MANAGER',
    'TEAM_LEADER',
    'LOGISTICS_MANAGER',
    'MILL_MANAGER',
  ];

  users = signal<User[]>([]);
  registrationRequests = signal<RegistrationRequest[]>([]);
  approvalInProgress = signal(new Set<string>());
  submitInProgress = signal(false);
  error = signal<string | null>(null);
  editingId = signal<string | null>(null);
  searchTerm = signal('');
  roleFilter = signal('ALL');
  currentPage = signal(1);
  selectedUser = signal<User | null>(null);
  readonly pageSize = 8;

  form = this.fb.nonNullable.group({
    email: ['', [Validators.required, Validators.email]],
    fullName: ['', Validators.required],
    role: ['FARMER', Validators.required],
  });

  ngOnInit(): void {
    this.load();
    this.loadRegistrationRequests();
  }

  load(): void {
    this.userService.findAll().subscribe({
      next: (list) => this.users.set(list),
      error: (e) => this.showError(e),
    });
  }

  loadRegistrationRequests(): void {
    this.userService.findPendingRegistrationRequests().subscribe({
      next: (requests) => this.registrationRequests.set(requests),
      error: (e) => this.showError(e),
    });
  }

  approveRegistration(request: RegistrationRequest): void {
    if (this.approvalInProgress().has(request.email)) return;

    this.approvalInProgress.update((emails) => new Set(emails).add(request.email));
    this.error.set(null);
    this.userService.approveRegistration(request.email)
      .pipe(finalize(() => this.approvalInProgress.update((emails) => {
        const next = new Set(emails);
        next.delete(request.email);
        return next;
      })))
      .subscribe({
        next: () => {
          this.load();
          this.loadRegistrationRequests();
        },
        error: (e) => this.showError(e),
      });
  }

  downloadRegistrationDocument(request: RegistrationRequest): void {
    this.userService.downloadRegistrationDocument(request.email).subscribe({
      next: (response) => {
        if (!response.body) {
          this.error.set('Le justificatif reçu est vide.');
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
      error: (e) => this.showError(e),
    });
  }

  rejectRegistration(request: RegistrationRequest): void {
    if (!confirm(`Refuser la demande de ${request.fullName} ?`)) return;
    this.error.set(null);
    this.userService.rejectRegistration(request.email).subscribe({
      next: () => this.loadRegistrationRequests(),
      error: (e) => this.showError(e),
    });
  }

  submit(): void {
    if (this.form.invalid || this.submitInProgress()) return;
    this.error.set(null);
    const v = this.form.getRawValue();
    const id = this.editingId();
    const role = this.roles.find((candidate) => candidate === v.role);
    if (!role) {
      this.error.set('Choisissez un rôle valide pour ce membre.');
      return;
    }

    const request$ = id
      ? this.userService.update(id, { fullName: v.fullName, role })
      : this.userService.invite({ email: v.email, fullName: v.fullName, role });

    this.submitInProgress.set(true);
    request$.pipe(finalize(() => this.submitInProgress.set(false))).subscribe({
      next: () => { this.cancelEdit(); this.load(); },
      error: (e) => {
        if (e.status === 409) this.load();
        this.showError(e);
      },
    });
  }

  edit(u: User): void {
    this.error.set(null);
    this.editingId.set(u.id);
    this.form.controls.email.disable();
    const supportedRole = this.roles.find((role) => role === u.role) ?? '';
    this.form.patchValue({ email: u.email, fullName: u.fullName, role: supportedRole });
  }

  cancelEdit(): void {
    this.editingId.set(null);
    this.form.controls.email.enable();
    this.form.reset({ email: '', fullName: '', role: 'FARMER' });
  }

  startNewUser(): void {
    this.cancelEdit();
    document.getElementById('fullName')?.focus();
  }

  countByRole(role: Role): number {
    return this.users().filter((user) => user.role === role).length;
  }

  countTeamMembers(): number {
    return this.users().filter((user) => user.role !== 'FARMER' && user.role !== 'ADMIN').length;
  }

  filteredUsers(): User[] {
    const query = this.searchTerm().trim().toLocaleLowerCase();
    return this.users().filter((user) => {
      const matchesQuery = !query || `${user.fullName} ${user.email}`.toLocaleLowerCase().includes(query);
      const matchesRole = this.roleFilter() === 'ALL' || user.role === this.roleFilter();
      return matchesQuery && matchesRole;
    });
  }

  visibleUsers(): User[] {
    const start = (this.currentPage() - 1) * this.pageSize;
    return this.filteredUsers().slice(start, start + this.pageSize);
  }

  pageCount(): number {
    return Math.max(1, Math.ceil(this.filteredUsers().length / this.pageSize));
  }

  displayedEnd(): number {
    return Math.min(this.currentPage() * this.pageSize, this.filteredUsers().length);
  }

  setSearch(value: string): void {
    this.searchTerm.set(value);
    this.currentPage.set(1);
  }

  setRoleFilter(value: string): void {
    this.roleFilter.set(value);
    this.currentPage.set(1);
  }

  view(u: User): void {
    this.userService.findById(u.id).subscribe({
      next: (user) => this.selectedUser.set(user),
      error: (e) => this.showError(e),
    });
  }

  roleLabel(role: string): string {
    const labels: Record<string, string> = {
      ADMIN: 'Administrateur',
      FARMER: 'Agriculteur',
      COLLECTION_MANAGER: 'Responsable de collecte',
      TEAM_LEADER: 'Chef d’équipe de récolte',
      LOGISTICS_MANAGER: 'Responsable logistique',
      MILL_MANAGER: 'Responsable du pressoir',
    };
    return labels[role] ?? `Rôle à corriger (${role})`;
  }

  remove(u: User): void {
    if (!confirm(`Supprimer ${u.fullName} ?`)) return;
    this.userService.delete(u.id).subscribe({
      next: () => this.load(),
      error: (e) => this.showError(e),
    });
  }

  private showError(e: any): void {
    if (e.status === 0) {
      this.error.set('Backend injoignable. Vérifie que Spring Boot tourne sur le port 8080.');
      return;
    }
    const body = e.error;
    if (body && typeof body === 'object') {
      this.error.set(Object.values(body).join(' | '));
    } else {
      this.error.set('Erreur inattendue');
    }
  }
}
