import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { DecimalPipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { PublicService } from '../../services/public.service';
import { PublicOrchard } from '../../models/public-orchard.model';

@Component({
  selector: 'app-public-home-page',
  imports: [DecimalPipe, RouterLink],
  templateUrl: './public-home-page.html',
  styleUrl: './public-home-page.css',
})
export class PublicHomePage implements OnInit {
  private readonly publicService = inject(PublicService);

  readonly orchards = signal<PublicOrchard[]>([]);
  readonly search = signal('');
  readonly loading = signal(true);
  readonly error = signal<string | null>(null);

  readonly filteredOrchards = computed(() => {
    const query = this.search().trim().toLocaleLowerCase('fr');
    if (!query) return this.orchards();
    return this.orchards().filter((orchard) =>
      [orchard.name, orchard.governorate, orchard.delegation, orchard.oliveVarieties]
        .some((value) => value?.toLocaleLowerCase('fr').includes(query)));
  });

  readonly governorateCount = computed(() =>
    new Set(this.orchards().map((orchard) => orchard.governorate)).size);

  readonly totalArea = computed(() =>
    this.orchards().reduce((total, orchard) => total + Number(orchard.area), 0));

  ngOnInit(): void {
    this.publicService.findOrchards().subscribe({
      next: (orchards) => {
        this.orchards.set(orchards);
        this.loading.set(false);
      },
      error: () => {
        this.error.set('Les informations publiques sont momentanément indisponibles.');
        this.loading.set(false);
      },
    });
  }

  maturityLabel(status: string): string {
    return {
      UNKNOWN: 'Maturité non évaluée',
      NOT_READY: 'Pas encore mûr',
      OPTIMAL: 'Maturité optimale',
      URGENT: 'Récolte urgente',
    }[status] ?? status;
  }
}
