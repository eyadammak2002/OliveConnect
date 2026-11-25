import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { DecimalPipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { FarmerDashboardService } from '../../services/farmer-dashboard.service';
import { AuthService } from '../../services/auth.service';
import { FarmerDashboard, MaturityStatus, OrchardStatus } from '../../models/orchard.model';

@Component({
  selector: 'app-farmer-dashboard-page',
  imports: [DecimalPipe, RouterLink],
  templateUrl: './farmer-dashboard-page.html',
  styleUrl: './farmer-dashboard-page.css',
})
export class FarmerDashboardPage implements OnInit {
  private readonly dashboardService = inject(FarmerDashboardService);
  private readonly authService = inject(AuthService);

  readonly dashboard = signal<FarmerDashboard | null>(null);
  readonly loading = signal(true);
  readonly error = signal<string | null>(null);
  readonly farmerName = this.authService.currentUser;
  readonly today = new Intl.DateTimeFormat('fr-TN', {
    weekday: 'long',
    day: 'numeric',
    month: 'long',
    year: 'numeric',
  }).format(new Date());

  readonly urgentOrchards = computed(() =>
    (this.dashboard()?.orchards ?? []).filter((orchard) =>
      orchard.maturityStatus === 'URGENT'));

  readonly optimalOrchards = computed(() =>
    (this.dashboard()?.orchards ?? []).filter((orchard) =>
      orchard.maturityStatus === 'OPTIMAL'));

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.error.set(null);
    this.dashboardService.find().subscribe({
      next: (dashboard) => {
        this.dashboard.set(dashboard);
        this.loading.set(false);
      },
      error: (response: { status?: number; error?: { error?: string } }) => {
        this.loading.set(false);
        this.error.set(response.status === 0
          ? 'Backend injoignable sur le port 8080.'
          : response.error?.error ?? 'Impossible de charger le tableau de bord.');
      },
    });
  }

  maturityLabel(status: MaturityStatus): string {
    return {
      UNKNOWN: 'À déterminer',
      NOT_READY: 'Pas mûr',
      OPTIMAL: 'Maturité optimale',
      URGENT: 'Récolte urgente',
    }[status];
  }

  statusLabel(status: OrchardStatus): string {
    return {
      ACTIVE: 'Actif',
      INACTIVE: 'Inactif',
      HARVESTING: 'Récolte en cours',
    }[status];
  }
}
