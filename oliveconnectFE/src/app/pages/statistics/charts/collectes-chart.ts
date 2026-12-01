import { Component, computed, effect, input, signal, untracked } from '@angular/core';
import { RouterLink } from '@angular/router';
import { CollecteBucket, CollecteItem } from '../../../models/admin-stats.model';
import { HarvestGranularity } from '../../../models/harvest-monitoring.model';
import { STATUS_COLORS, bucketLabel, fmtDay, fmtTonnes, niceMax } from '../stats-format';

type StatusKey = 'completed' | 'inProgress' | 'planned' | 'cancelled';

const STATUS_DEFS: { key: StatusKey; label: string; tour: string }[] = [
  { key: 'completed', label: 'Terminées', tour: 'COMPLETED' },
  { key: 'inProgress', label: 'En cours', tour: 'IN_PROGRESS' },
  { key: 'planned', label: 'Planifiées', tour: 'PLANNED' },
  { key: 'cancelled', label: 'Annulées', tour: 'CANCELLED' },
];

/** Collectes par période (barres empilées par statut) ; clic sur une barre : liste des collectes de la période. */
@Component({
  selector: 'app-stats-collectes-chart',
  imports: [RouterLink],
  templateUrl: './collectes-chart.html',
  styleUrls: ['./charts.css'],
})
export class StatsCollectesChart {
  readonly buckets = input.required<CollecteBucket[]>();
  readonly items = input.required<CollecteItem[]>();
  readonly granularity = input.required<HarvestGranularity>();

  readonly statuses = STATUS_DEFS;
  readonly colors = STATUS_COLORS;
  readonly hidden = signal<ReadonlySet<StatusKey>>(new Set());
  readonly hover = signal<{ index: number; status: StatusKey } | null>(null);
  readonly selected = signal<number | null>(null);

  readonly isEmpty = computed(() => this.buckets().every((b) => !b.completed && !b.inProgress && !b.planned && !b.cancelled));
  readonly chart = computed(() => {
    const buckets = this.buckets();
    const visible = STATUS_DEFS.filter((s) => !this.hidden().has(s.key));
    const max = niceMax(Math.max(1, ...buckets.map((b) => visible.reduce((sum, s) => sum + b[s.key], 0))));
    const bars = buckets.map((bucket, index) => {
      let base = 0;
      const segments = visible.filter((s) => bucket[s.key] > 0).map((s) => {
        const height = (bucket[s.key] / max) * 100;
        const segment = { key: s.key, label: s.label, count: bucket[s.key], bottom: base, height };
        base += height;
        return segment;
      });
      return { index, bucket, segments, total: visible.reduce((sum, s) => sum + bucket[s.key], 0) };
    });
    const ticks = [1, 0.5, 0].map((t) => ({ value: Math.round(max * t), top: (1 - t) * 100 }));
    return { bars, ticks, labelEvery: Math.max(1, Math.ceil(buckets.length / 10)) };
  });

  readonly selectedBucket = computed(() => {
    const index = this.selected();
    return index === null ? null : this.buckets()[index] ?? null;
  });
  readonly selectedItems = computed(() => {
    const bucket = this.selectedBucket();
    if (!bucket) return [];
    const shown = new Set(STATUS_DEFS.filter((s) => !this.hidden().has(s.key)).map((s) => s.tour));
    return this.items().filter((item) => item.day >= bucket.from && item.day <= bucket.to && shown.has(item.status));
  });

  constructor() {
    effect(() => {
      this.buckets();
      untracked(() => { this.selected.set(null); this.hover.set(null); });
    });
  }

  toggle(key: StatusKey): void {
    const next = new Set(this.hidden());
    if (next.has(key)) next.delete(key); else if (next.size < STATUS_DEFS.length - 1) next.add(key);
    this.hidden.set(next);
  }

  select(index: number): void {
    this.selected.set(this.selected() === index ? null : index);
  }

  label(bucket: CollecteBucket, long = false): string {
    return bucketLabel(bucket.from, bucket.to, this.granularity(), long);
  }

  statusLabel(status: string): string {
    return { COMPLETED: 'Terminée', IN_PROGRESS: 'En cours', PLANNED: 'Planifiée', CANCELLED: 'Annulée' }[status] ?? status;
  }

  day(value: string): string {
    return fmtDay(value);
  }

  tonnes(value: number | null): string {
    return value === null ? '—' : `${fmtTonnes(value)} t`;
  }

  reference(id: string): string {
    return `TRN-${id.slice(0, 8).toUpperCase()}`;
  }
}
