import { Component, OnDestroy, OnInit, computed, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { finalize } from 'rxjs';
import { DiagnosisService } from '../../services/diagnosis.service';
import { OrchardService } from '../../services/orchard.service';
import { Orchard } from '../../models/orchard.model';
import { Diagnosis, DiagnosisImageType } from '../../models/diagnosis.model';

type DiagnosisView = 'analyze' | 'result' | 'history';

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
  readonly historyLoading = signal(false);
  readonly analyzing = signal(false);
  readonly error = signal<string | null>(null);
  readonly previewUrl = signal<string | null>(null);
  readonly imageUrl = signal<string | null>(null);
  readonly page = signal(0);
  readonly totalPages = signal(0);
  readonly totalItems = signal(0);
  readonly dragging = signal(false);

  /** Vue affichée : formulaire d'analyse, résultat d'un diagnostic ou historique. */
  readonly view = signal<DiagnosisView>('analyze');
  /** Vue d'où vient le résultat affiché, pour le bouton « Retour ». */
  readonly resultOrigin = signal<'analyze' | 'history'>('analyze');

  readonly imageTypes: { value: DiagnosisImageType; label: string }[] = [
    { value: 'LEAF', label: 'Feuille' },
    { value: 'BRANCH', label: 'Branche' },
    { value: 'FRUIT', label: 'Fruit' },
  ];

  /** Numéros de page affichés (fenêtre de 5 pages autour de la page courante). */
  readonly pageNumbers = computed(() => {
    const total = this.totalPages();
    const start = Math.max(0, Math.min(this.page() - 2, total - 5));
    const end = Math.min(total, start + 5);
    return Array.from({ length: end - start }, (_, index) => start + index);
  });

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
        if (orchards.length === 1) this.selectedOrchardId = orchards[0].id;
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

  // ---------- Navigation ----------

  openAnalyze(): void {
    this.error.set(null);
    this.selected.set(null);
    this.revokeDetail();
    this.clearImage();
    this.view.set('analyze');
  }

  openHistory(): void {
    this.error.set(null);
    this.selected.set(null);
    this.revokeDetail();
    this.view.set('history');
    this.loadHistory();
  }

  backFromResult(): void {
    if (this.resultOrigin() === 'history') {
      this.selected.set(null);
      this.revokeDetail();
      this.view.set('history');
    } else {
      this.openAnalyze();
    }
  }

  // ---------- Import de la photo ----------

  onFileSelected(event: Event): void {
    const input = event.target as HTMLInputElement;
    this.acceptFile(input.files?.[0] ?? null);
    if (!this.selectedFile) input.value = '';
  }

  onDragOver(event: DragEvent): void {
    event.preventDefault();
    this.dragging.set(true);
  }

  onDragLeave(): void {
    this.dragging.set(false);
  }

  onDrop(event: DragEvent): void {
    event.preventDefault();
    this.dragging.set(false);
    this.acceptFile(event.dataTransfer?.files?.[0] ?? null);
  }

  removeImage(input: HTMLInputElement): void {
    input.value = '';
    this.clearImage();
  }

  private acceptFile(file: File | null): void {
    this.error.set(null);
    this.revokePreview();
    this.selectedFile = null;
    if (!file) return;
    if (!['image/jpeg', 'image/png'].includes(file.type)) {
      this.error.set('Formats acceptés : JPG, JPEG ou PNG uniquement.');
      return;
    }
    if (file.size > 5 * 1024 * 1024) {
      this.error.set('La taille maximale autorisée est de 5 Mo.');
      return;
    }
    this.selectedFile = file;
    this.previewObjectUrl = URL.createObjectURL(file);
    this.previewUrl.set(this.previewObjectUrl);
  }

  private clearImage(): void {
    this.selectedFile = null;
    this.revokePreview();
  }

  // ---------- Analyse ----------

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
        next: (diagnosis) => this.showResult(diagnosis, 'analyze'),
        error: (error) => {
          this.error.set(error.error?.error ?? 'Impossible de lancer l’analyse. Réessayez plus tard.');
        },
      });
  }

  // ---------- Historique ----------

  loadHistory(page = this.page()): void {
    this.historyLoading.set(true);
    this.service.findMine({
      orchardId: this.orchardFilter || undefined,
      disease: this.diseaseFilter.trim() || undefined,
      fromDate: this.fromDate || undefined,
      toDate: this.toDate || undefined,
      page,
      size: 10,
    }).pipe(finalize(() => this.historyLoading.set(false))).subscribe({
      next: (result) => {
        this.history.set(result.items);
        this.page.set(result.page);
        this.totalPages.set(result.totalPages);
        this.totalItems.set(result.totalItems);
      },
      error: (error) => this.error.set(error.error?.error ?? 'Impossible de charger l’historique.'),
    });
  }

  hasActiveFilters(): boolean {
    return !!(this.diseaseFilter.trim() || this.orchardFilter || this.fromDate || this.toDate);
  }

  resetFilters(): void {
    this.diseaseFilter = '';
    this.orchardFilter = '';
    this.fromDate = '';
    this.toDate = '';
    this.loadHistory(0);
  }

  openDetail(diagnosis: Diagnosis): void {
    this.showResult(diagnosis, 'history');
  }

  deleteDiagnosis(diagnosis: Diagnosis): void {
    if (!confirm('Supprimer définitivement ce diagnostic ?')) return;
    this.service.delete(diagnosis.id).subscribe({
      next: () => {
        this.selected.set(null);
        this.revokeDetail();
        this.view.set('history');
        this.loadHistory(this.page());
      },
      error: (error) => this.error.set(error.error?.error ?? 'Suppression impossible.'),
    });
  }

  // ---------- Libellés ----------

  statusLabel(status: Diagnosis['status']): string {
    return {
      DETECTED: 'Maladie détectée',
      NO_DETECTION: 'Aucune détection',
      UNCERTAIN: 'Résultat incertain',
    }[status];
  }

  imageTypeLabel(type: DiagnosisImageType): string {
    return this.imageTypes.find((item) => item.value === type)?.label ?? type;
  }

  resultTitle(diagnosis: Diagnosis): string {
    return diagnosis.status === 'NO_DETECTION' ? 'Aucune maladie détectée' : this.diseaseLabel(diagnosis.diseaseName);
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

  /** Recommandations du modèle qui ne répètent pas une étape du plan d'action. */
  extraRecommendations(diagnosis: Diagnosis): string[] {
    const steps = new Set(this.actionPlan(diagnosis).map((step) => step.trim().toLowerCase()));
    return diagnosis.recommendations.filter((item) => !steps.has(item.trim().toLowerCase()));
  }

  // ---------- Interne ----------

  private showResult(diagnosis: Diagnosis, origin: 'analyze' | 'history'): void {
    this.error.set(null);
    this.resultOrigin.set(origin);
    this.selected.set(diagnosis);
    this.view.set('result');
    this.loadDetailImage(diagnosis.id);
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
