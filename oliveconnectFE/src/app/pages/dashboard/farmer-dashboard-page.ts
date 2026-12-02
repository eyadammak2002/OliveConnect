import { TranslatePipe, LocaleNumberPipe, LocaleDatePipe } from '../../i18n/i18n.pipes';
import { Component, OnInit, computed, effect, inject, signal, untracked } from '@angular/core';
import { enumLabel, lang, locale } from '../../i18n/i18n.service';
import { RouterLink } from '@angular/router';
import { FarmerDashboardService } from '../../services/farmer-dashboard.service';
import { AuthService } from '../../services/auth.service';
import { FarmerDashboard, MaturityStatus, OrchardStatus } from '../../models/orchard.model';
import { OrchardService } from '../../services/orchard.service';
import { WeatherService } from '../../services/weather.service';
import { WeatherBundle } from '../../models/weather.model';

@Component({
  selector: 'app-farmer-dashboard-page',
  imports: [TranslatePipe, LocaleNumberPipe, LocaleDatePipe, RouterLink],
  templateUrl: './farmer-dashboard-page.html',
  styleUrl: './farmer-dashboard-page.css',
})
export class FarmerDashboardPage implements OnInit {
  private readonly dashboardService = inject(FarmerDashboardService);
  private readonly authService = inject(AuthService);
  private readonly orchardService = inject(OrchardService);
  private readonly weatherService = inject(WeatherService);

  readonly dashboard = signal<FarmerDashboard | null>(null);
  readonly weatherSummary = signal<WeatherBundle | null>(null);
  readonly loading = signal(true);
  readonly error = signal<string | null>(null);
  readonly farmerName = this.authService.currentUser;
  readonly today = new Intl.DateTimeFormat(locale(), {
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

  readonly healthBreakdown = computed(() => {
    const orchards = this.dashboard()?.orchards ?? [];
    return {
      optimal: orchards.filter((orchard) => orchard.maturityStatus === 'OPTIMAL').length,
      good: orchards.filter((orchard) => orchard.maturityStatus === 'NOT_READY').length,
      average: orchards.filter((orchard) => orchard.maturityStatus === 'UNKNOWN').length,
      poor: orchards.filter((orchard) => orchard.maturityStatus === 'URGENT').length,
    };
  });
  readonly healthGradient = computed(() => {
    const { optimal, good, average, poor } = this.healthBreakdown();
    const total = optimal + good + average + poor;
    if (!total) return 'conic-gradient(#93cd70 0 35%, #c4de6a 35% 75%, #e8c858 75% 90%, #d17e4f 90% 100%)';
    const first = optimal / total * 100;
    const second = first + good / total * 100;
    const third = second + average / total * 100;
    return `conic-gradient(#93cd70 0 ${first}%, #c4de6a ${first}% ${second}%, #e8c858 ${second}% ${third}%, #d17e4f ${third}% 100%)`;
  });
  readonly readinessScore = computed(() => {
    const data = this.dashboard();
    if (!data?.orchardCount) return 0;
    return Math.round((data.optimalOrchardCount / data.orchardCount) * 100);
  });
  readonly mapOrchards = computed(() => (this.dashboard()?.orchards ?? []).slice(0, 6));
  readonly priorityOrchards = computed(() => (this.dashboard()?.orchards ?? [])
    .filter((orchard) => orchard.maturityStatus === 'URGENT' || orchard.maturityStatus === 'OPTIMAL')
    .slice(0, 3));
  readonly selectedOrchard = signal<FarmerDashboard['orchards'][number] | null>(null);
  readonly markerPositions = [
    { x: 21, y: 58 }, { x: 37, y: 39 }, { x: 53, y: 61 },
    { x: 66, y: 34 }, { x: 79, y: 55 }, { x: 44, y: 25 },
  ];


  constructor() {
    // Textes météo (conditions, alertes, conseils) produits par le serveur dans la langue demandée :
    // rechargés sans indicateur de chargement quand la langue change.
    let current = lang();
    effect(() => {
      const next = lang();
      if (next !== current) { current = next; untracked(() => { if (this.weatherSummary()) this.loadWeatherSummary(); }); }
    });
  }

  ngOnInit(): void {
    this.load();
    this.loadWeatherSummary();
  }

  selectOrchard(orchard: FarmerDashboard['orchards'][number] | null): void {
    this.selectedOrchard.set(orchard);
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
          ? 'common.errors.unreachable'
          : response.error?.error ?? 'farmDash.errLoad');
      },
    });
  }

  private loadWeatherSummary(): void {
    this.orchardService.findMine().subscribe({
      next: (orchards) => {
        const locatedOrchard = orchards.find((orchard) =>
          orchard.latitude !== null && orchard.longitude !== null);
        if (!locatedOrchard) return;
        this.weatherService.current(locatedOrchard.id).subscribe({
          next: (weather) => this.weatherSummary.set(weather),
        });
      },
    });
  }

  weatherIcon(code: number): string {
    if (code === 0 || code === 1) return '☀';
    if (code === 2 || code === 3) return '☁';
    if (code >= 51 && code <= 67 || code >= 80 && code <= 82) return '☂';
    if (code >= 95) return 'ϟ';
    return '◌';
  }

  maturityLabel(status: MaturityStatus): string {
    return enumLabel('maturityStatus', status);
  }

  statusLabel(status: OrchardStatus): string {
    return enumLabel('orchardStatus', status);
  }
}
