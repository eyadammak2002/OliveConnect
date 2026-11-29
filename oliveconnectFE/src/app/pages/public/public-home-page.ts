import { Component, OnDestroy, OnInit, computed, inject, signal } from '@angular/core';
import { DecimalPipe } from '@angular/common';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { PublicService } from '../../services/public.service';
import { PublicOrchard } from '../../models/public-orchard.model';

@Component({
  selector: 'app-public-home-page',
  imports: [DecimalPipe, RouterLink],
  templateUrl: './public-home-page.html',
  styleUrl: './public-home-page.css',
})
export class PublicHomePage implements OnInit, OnDestroy {
  private readonly publicService = inject(PublicService);
  private readonly route = inject(ActivatedRoute);

  readonly orchards = signal<PublicOrchard[]>([]);
  readonly search = signal('');
  readonly statusFilter = signal<'ALL' | 'URGENT'>('ALL');
  readonly loading = signal(true);
  readonly error = signal<string | null>(null);

  /** Carrousel du Hero : index des images 1.jpeg, 2.jpeg, 3.jpeg */
  readonly heroSlides = [0, 1, 2];
  readonly currentYear = new Date().getFullYear();
  readonly newsletterMessage = signal('');
  readonly activeSlide = signal(0);
  private static readonly SLIDE_DELAY_MS = 5000;
  private slideTimer?: ReturnType<typeof setInterval>;

  readonly filteredOrchards = computed(() => {
    const query = this.search().trim().toLocaleLowerCase('fr');
    const status = this.statusFilter();
    return this.orchards().filter((orchard) =>
      (status === 'ALL' || orchard.maturityStatus === 'URGENT') &&
      (!query || [orchard.name, orchard.governorate, orchard.delegation, orchard.oliveVarieties]
        .some((value) => value?.toLocaleLowerCase('fr').includes(query))));
  });

  readonly governorateCount = computed(() =>
    new Set(this.orchards().map((orchard) => orchard.governorate)).size);

  readonly totalArea = computed(() =>
    this.orchards().reduce((total, orchard) => total + Number(orchard.area), 0));

  ngOnInit(): void {
    this.startSlideTimer();
    this.search.set(this.route.snapshot.queryParamMap.get('search') ?? '');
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

  ngOnDestroy(): void {
    clearInterval(this.slideTimer);
  }

  /** Changement manuel : affiche l'image choisie et relance le compte à rebours de 5 s */
  /** Newsletter : pas encore de backend, on confirme seulement la saisie. */
  subscribeNewsletter(event: Event, input: HTMLInputElement): void {
    event.preventDefault();
    if (!input.checkValidity()) {
      this.newsletterMessage.set('Veuillez saisir une adresse email valide.');
      return;
    }
    this.newsletterMessage.set("L'inscription à la newsletter sera bientôt disponible.");
    input.value = '';
  }

  goToSlide(index: number): void {
    this.activeSlide.set(index);
    this.startSlideTimer();
  }

  private startSlideTimer(): void {
    clearInterval(this.slideTimer);
    this.slideTimer = setInterval(
      () => this.activeSlide.update((i) => (i + 1) % this.heroSlides.length),
      PublicHomePage.SLIDE_DELAY_MS,
    );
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
