import { Component, OnDestroy, OnInit, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { finalize } from 'rxjs';
import { DiagnosisService } from '../../services/diagnosis.service';
import { OrchardService } from '../../services/orchard.service';
import { Orchard } from '../../models/orchard.model';
import { Diagnosis, DiagnosisImageType } from '../../models/diagnosis.model';

@Component({
  selector: 'app-diagnosis-page',
  imports: [DatePipe, FormsModule],
  templateUrl: './diagnosis-page.html',
  styleUrl: './diagnosis-page.css',
})
export class DiagnosisPage implements OnInit, OnDestroy {
  private readonly service = inject(DiagnosisService);
  private readonly orchardService = inject(OrchardService);

  readonly orchards = signal<Orchard[]>([]);
  readonly history = signal<Diagnosis[]>([]);
  readonly selected = signal<Diagnosis | null>(null);
  readonly loading = signal(true);
  readonly analyzing = signal(false);
  readonly error = signal<string | null>(null);
  readonly previewUrl = signal<string | null>(null);
  readonly imageUrl = signal<string | null>(null);
  readonly page = signal(0);
  readonly totalPages = signal(0);
  readonly tab = signal<'analyze' | 'history'>('analyze');
  readonly diseaseGuides = [
    {
      name: 'Œil de paon',
      scientificName: 'Tache foliaire de l’olivier',
      signs: 'Taches rondes sombres sur les feuilles, parfois entourées d’un halo jaune; chute prématurée possible.',
      actions: [
        'Vérifiez plusieurs feuilles, sur plusieurs arbres, et photographiez les deux faces.',
        'Notez si les feuilles touchées tombent et si les symptômes progressent après des périodes humides.',
        'Demandez confirmation à un conseiller agricole avant toute intervention.',
      ],
      alert: 'Demandez rapidement conseil si la chute des feuilles ou la progression est importante.',
    },
    {
      name: 'Mouche de l’olive',
      scientificName: 'Attaque des fruits',
      signs: 'Petits points de ponte ou galeries dans les olives; les marques seules ne suffisent pas à confirmer.',
      actions: [
        'Inspectez un échantillon de fruits de plusieurs arbres et notez la proportion touchée.',
        'Photographiez les olives intactes et coupées, avec une date et le nom du verger.',
        'Demandez un avis local sur la surveillance et les moyens autorisés avant d’agir.',
      ],
      alert: 'Faites évaluer la situation avant la récolte si de nombreux fruits semblent atteints.',
    },
    {
      name: 'Anthracnose',
      scientificName: 'Maladie pouvant toucher les fruits',
      signs: 'Altérations ou pourritures sur les olives; les symptômes peuvent ressembler à d’autres dégâts.',
      actions: [
        'Photographiez les fruits atteints sur l’arbre et après prélèvement, sans mélanger les échantillons.',
        'Observez si plusieurs arbres ou secteurs du verger présentent les mêmes signes.',
        'Faites confirmer la cause avant de modifier la récolte ou d’appliquer un produit.',
      ],
      alert: 'Contactez un conseiller si les fruits se dégradent rapidement ou sur une grande partie du verger.',
    },
    {
      name: 'Tuberculose de l’olivier',
      scientificName: 'Chancre bactérien — suspicion à confirmer',
      signs: 'Renflements ou excroissances sur rameaux et branches; une image seule ne confirme pas la maladie.',
      actions: [
        'Prenez des photos rapprochées et une photo d’ensemble de la branche et de l’arbre.',
        'Évitez de déplacer des outils d’un arbre suspect à un autre avant nettoyage.',
        'Demandez un avis professionnel avant la taille ou l’élimination de branches.',
      ],
      alert: 'Faites examiner les branches si les excroissances augmentent ou si des rameaux dépérissent.',
    },
    {
      name: 'Stress hydrique ou nutritionnel',
      scientificName: 'Facteur non infectieux pouvant ressembler à une maladie',
      signs: 'Feuilles flétries ou jaunissantes, croissance réduite ou dessèchement; plusieurs causes sont possibles.',
      actions: [
        'Vérifiez l’humidité du sol, l’état de l’irrigation et les différences entre zones du verger.',
        'Notez les dates d’arrosage, la météo récente et les pratiques agricoles.',
        'Demandez un diagnostic de terrain avant d’ajouter de l’eau, un engrais ou un amendement.',
      ],
      alert: 'Demandez conseil si le dépérissement s’étend ou touche plusieurs arbres.',
    },
  ];

  selectedOrchardId = '';
  imageType: DiagnosisImageType = 'LEAF';
  selectedFile: File | null = null;
  diseaseFilter = '';
  orchardFilter = '';
  fromDate = '';
  toDate = '';
  private previewObjectUrl: string | null = null;
  private detailObjectUrl: string | null = null;

  ngOnInit(): void {
    this.orchardService.findMine().subscribe({
      next: (orchards) => {
        this.orchards.set(orchards);
        this.loading.set(false);
      },
      error: () => {
        this.error.set('Impossible de charger vos vergers.');
        this.loading.set(false);
      },
    });
  }

  ngOnDestroy(): void {
    this.revokePreview();
    this.revokeDetail();
  }

  onFileSelected(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0] ?? null;
    this.error.set(null);
    this.revokePreview();
    if (!file) {
      this.selectedFile = null;
      return;
    }
    if (!['image/jpeg', 'image/png'].includes(file.type)) {
      this.selectedFile = null;
      this.error.set('Formats acceptés : JPG, JPEG ou PNG uniquement.');
      input.value = '';
      return;
    }
    if (file.size > 5 * 1024 * 1024) {
      this.selectedFile = null;
      this.error.set('La taille maximale autorisée est de 5 Mo.');
      input.value = '';
      return;
    }
    this.selectedFile = file;
    this.previewObjectUrl = URL.createObjectURL(file);
    this.previewUrl.set(this.previewObjectUrl);
  }

  removeImage(input: HTMLInputElement): void {
    input.value = '';
    this.selectedFile = null;
    this.revokePreview();
  }

  analyze(): void {
    if (!this.selectedOrchardId) {
      this.error.set('Sélectionnez une exploitation ou un verger.');
      return;
    }
    if (!this.selectedFile || this.analyzing()) return;
    this.error.set(null);
    this.analyzing.set(true);
    this.service.analyze(this.selectedOrchardId, this.imageType, this.selectedFile)
      .pipe(finalize(() => this.analyzing.set(false)))
      .subscribe({
        next: (diagnosis) => {
          this.selected.set(diagnosis);
          this.loadDetailImage(diagnosis.id);
        },
        error: (error) => {
          this.error.set(error.error?.error ?? 'Impossible de lancer l’analyse. Réessayez plus tard.');
        },
      });
  }

  openHistory(): void {
    this.tab.set('history');
    this.selected.set(null);
    this.loadHistory();
  }

  loadHistory(page = this.page()): void {
    this.loading.set(true);
    this.service.findMine({
      orchardId: this.orchardFilter || undefined,
      disease: this.diseaseFilter || undefined,
      fromDate: this.fromDate || undefined,
      toDate: this.toDate || undefined,
      page,
      size: 10,
    }).pipe(finalize(() => this.loading.set(false))).subscribe({
      next: (result) => {
        this.history.set(result.items);
        this.page.set(result.page);
        this.totalPages.set(result.totalPages);
      },
      error: (error) => this.error.set(error.error?.error ?? 'Impossible de charger l’historique.'),
    });
  }

  resetFilters(): void {
    this.diseaseFilter = '';
    this.orchardFilter = '';
    this.fromDate = '';
    this.toDate = '';
    this.loadHistory(0);
  }

  openDetail(diagnosis: Diagnosis): void {
    this.selected.set(diagnosis);
    this.loadDetailImage(diagnosis.id);
  }

  closeDetail(): void {
    this.selected.set(null);
    this.revokeDetail();
  }

  deleteDiagnosis(diagnosis: Diagnosis): void {
    if (!confirm('Supprimer définitivement ce diagnostic ?')) return;
    this.service.delete(diagnosis.id).subscribe({
      next: () => {
        this.closeDetail();
        this.loadHistory(this.page());
      },
      error: (error) => this.error.set(error.error?.error ?? 'Suppression impossible.'),
    });
  }

  statusLabel(status: Diagnosis['status']): string {
    return {
      DETECTED: 'Maladie détectée',
      NO_DETECTION: 'Aucune détection',
      UNCERTAIN: 'Résultat incertain',
    }[status];
  }

  confidencePercent(confidence: number | null): number {
    return confidence === null ? 0 : Math.round(confidence * 100);
  }

  diseaseLabel(diseaseName: string | null): string {
    if (!diseaseName) return 'Maladie non identifiée';
    const name = diseaseName.toLowerCase();
    if (name.includes('peacock') || name.includes('cycloconium') || name.includes('oeil de paon') || name.includes('œil de paon')) {
      return 'Œil de paon';
    }
    if (name.includes('anthracnose') || name.includes('colletotrichum')) return 'Anthracnose';
    if (name.includes('olive knot') || name.includes('olive_knot') || name.includes('pseudomonas') || name.includes('tuberculose')) {
      return 'Tuberculose de l’olivier';
    }
    if (name.includes('fruit fly') || name.includes('fruit_fly') || name.includes('bactrocera') || name.includes('mouche')) {
      return 'Mouche de l’olive';
    }
    return diseaseName;
  }

  actionPlan(diagnosis: Diagnosis): string[] {
    if (diagnosis.status === 'NO_DETECTION') {
      return [
        'Continuez l’observation : une absence de détection ne garantit pas que l’arbre est sain.',
        'Si les symptômes persistent, reprenez des photos nettes de plusieurs parties de l’arbre.',
        'Notez la date, le verger et l’évolution, puis demandez conseil si l’état se dégrade.',
      ];
    }
    if (diagnosis.status === 'UNCERTAIN') {
      return [
        'Ne prenez pas de décision de traitement sur la base de ce score seul.',
        'Photographiez plusieurs feuilles, rameaux ou fruits, y compris une vue d’ensemble de l’arbre.',
        'Faites confirmer la suspicion par un conseiller agricole ou un spécialiste local.',
      ];
    }
    const steps = [
      'Inspectez quelques arbres voisins pour voir si les mêmes signes sont présents.',
      'Conservez des photos datées et notez la zone touchée et l’évolution des symptômes.',
      'Faites confirmer l’identification par un conseiller agricole avant toute intervention.',
    ];
    if (this.diseaseLabel(diagnosis.diseaseName) === 'Tuberculose de l’olivier') {
      steps.splice(1, 0, 'Nettoyez les outils avant de les utiliser sur un autre arbre suspect.');
    }
    return steps;
  }

  private loadDetailImage(id: string): void {
    this.revokeDetail();
    this.service.findImage(id).subscribe({
      next: (blob) => {
        this.detailObjectUrl = URL.createObjectURL(blob);
        this.imageUrl.set(this.detailObjectUrl);
      },
      error: () => this.imageUrl.set(null),
    });
  }

  private revokePreview(): void {
    if (this.previewObjectUrl) URL.revokeObjectURL(this.previewObjectUrl);
    this.previewObjectUrl = null;
    this.previewUrl.set(null);
  }

  private revokeDetail(): void {
    if (this.detailObjectUrl) URL.revokeObjectURL(this.detailObjectUrl);
    this.detailObjectUrl = null;
    this.imageUrl.set(null);
  }
}
