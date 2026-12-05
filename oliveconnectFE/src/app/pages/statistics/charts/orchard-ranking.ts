import { TranslatePipe } from '../../../i18n/i18n.pipes';
import { enumLabel, locale, translate } from '../../../i18n/i18n.service';
import { Component, computed, effect, input, output, signal, untracked } from '@angular/core';
import { OrchardRank } from '../../../models/admin-stats.model';
import { fmtDay, fmtPercent, fmtSigned, fmtTonnes, trendDirection } from '../stats-format';

type SortKey = 'rank' | 'name' | 'harvested' | 'estimated' | 'collectes' | 'contribution' | 'variation' | 'last';
type StatusFilter = 'ALL' | 'ACTIVE' | 'INACTIVE';

const PAGE_SIZE = 10;

/** Classement des vergers : tri, recherche, filtres, pagination, export CSV et détail au clic. */
@Component({
  imports: [TranslatePipe],
  selector: 'app-stats-orchard-ranking',
  templateUrl: './orchard-ranking.html',
  styleUrls: ['./charts.css', './orchard-ranking.css'],
})
export class StatsOrchardRanking {
  readonly ranking = input.required<OrchardRank[]>();
  /** Suffixe du nom de fichier exporté (période). */
  readonly exportName = input('');
  readonly orchardSelect = output<OrchardRank>();

  readonly search = signal('');
  readonly status = signal<StatusFilter>('ALL');
  readonly region = signal('');
  readonly sort = signal<{ key: SortKey; dir: 1 | -1 }>({ key: 'rank', dir: 1 });
  readonly page = signal(0);

  readonly columns: { key: SortKey; label: string; num?: boolean }[] = [
    { key: 'rank', get label() { return translate('charts.ranking.rank'); }, num: true },
    { key: 'name', get label() { return translate('charts.ranking.orchard'); } },
    { key: 'harvested', get label() { return translate('charts.ranking.harvested'); }, num: true },
    { key: 'estimated', get label() { return translate('charts.ranking.estimated'); }, num: true },
    { key: 'collectes', get label() { return translate('charts.ranking.collectes'); }, num: true },
    { key: 'contribution', get label() { return translate('charts.ranking.contribution'); } },
    { key: 'variation', get label() { return translate('charts.ranking.change'); }, num: true },
    { key: 'last', get label() { return translate('charts.ranking.last'); } },
  ];

  /** Rang = position dans le classement serveur (récolte décroissante), indépendant du tri d'affichage. */
  readonly ranked = computed(() => this.ranking().map((row, index) => ({ row, rank: index + 1 })));
  readonly regions = computed(() => [...new Set(this.ranking().map((r) => r.region).filter((r): r is string => !!r))]
    .sort((a, b) => a.localeCompare(b, 'fr')));
  readonly maxContribution = computed(() => Math.max(1, ...this.ranking().map((r) => r.contributionPercent ?? 0)));

  readonly filtered = computed(() => {
    const query = this.normalize(this.search());
    const status = this.status();
    const region = this.region();
    const { key, dir } = this.sort();
    /** null : donnée non renseignée, toujours classée en fin de liste quel que soit le sens du tri. */
    const value = (item: { row: OrchardRank; rank: number }): number | string | null => {
      switch (key) {
        case 'rank': return item.rank;
        case 'name': return item.row.name ?? '';
        case 'harvested': return item.row.harvestedTonnes;
        case 'estimated': return item.row.estimatedTonnes;
        case 'collectes': return item.row.collectes;
        case 'contribution': return item.row.contributionPercent;
        case 'variation': return item.row.variationPercent;
        case 'last': return item.row.lastCollecteDay;
      }
    };
    return this.ranked()
      .filter(({ row }) => status === 'ALL' || row.status === status)
      .filter(({ row }) => !region || row.region === region)
      .filter(({ row }) => !query || [row.name, row.farmerName, row.region].some((v) => v && this.normalize(v).includes(query)))
      .sort((a, b) => {
        const va = value(a);
        const vb = value(b);
        if (va === null || vb === null) return va === vb ? a.rank - b.rank : va === null ? 1 : -1;
        const cmp = typeof va === 'string' ? va.localeCompare(vb as string, 'fr') : va === vb ? 0 : va < (vb as number) ? -1 : 1;
        return cmp * dir || a.rank - b.rank;
      });
  });
  readonly pageCount = computed(() => Math.max(1, Math.ceil(this.filtered().length / PAGE_SIZE)));
  readonly rows = computed(() => this.filtered().slice(this.page() * PAGE_SIZE, (this.page() + 1) * PAGE_SIZE));

  constructor() {
    // Retour à la première page quand les données ou les filtres changent.
    effect(() => {
      this.ranking(); this.search(); this.status(); this.region(); this.sort();
      untracked(() => this.page.set(0));
    });
  }

  sortBy(key: SortKey): void {
    const current = this.sort();
    const defaultDir: 1 | -1 = key === 'rank' || key === 'name' ? 1 : -1;
    this.sort.set({ key, dir: current.key === key ? (current.dir === 1 ? -1 : 1) : defaultDir });
  }

  ariaSort(key: SortKey): 'ascending' | 'descending' | 'none' {
    const sort = this.sort();
    return sort.key !== key ? 'none' : sort.dir === 1 ? 'ascending' : 'descending';
  }

  exportCsv(): void {
    const header = [translate('charts.ranking.rank'), translate('charts.ranking.orchard'), translate('charts.ranking.farmer'), translate('charts.ranking.region'), translate('charts.ranking.harvestedT'), translate('charts.ranking.estimatedT'), translate('charts.ranking.collectes'), translate('charts.completed'),
      translate('charts.ranking.contributionPct'), translate('charts.ranking.prevHarvestedT'), translate('charts.ranking.changePct'), translate('charts.ranking.last'), translate('common.status')];
    const lines = this.filtered().map(({ row, rank }) => [rank, row.name ?? '', row.farmerName ?? '', row.region ?? '',
      num(row.harvestedTonnes), num(row.estimatedTonnes), row.collectes, row.completedCollectes, num(row.contributionPercent),
      num(row.previousHarvestedTonnes), num(row.variationPercent), row.lastCollecteDay ?? '',
      row.status === 'ACTIVE' ? translate('charts.ranking.active') : translate('charts.ranking.inactive')]);
    downloadCsv(`${translate('charts.ranking.file')}${this.exportName() ? '-' + this.exportName() : ''}.csv`, [header, ...lines]);
  }

  t(value: number | null): string {
    return value === null ? '—' : `${fmtTonnes(value)} t`;
  }

  pct(value: number | null): string {
    return fmtPercent(value);
  }

  signed(value: number | null): string {
    return fmtSigned(value);
  }

  direction(value: number | null): string {
    return trendDirection(value);
  }

  day(value: string | null): string {
    return fmtDay(value);
  }

  place(row: OrchardRank): string {
    return [row.farmerName, row.region].filter((v): v is string => !!v).join(' · ') || '—';
  }

  private normalize(value: string): string {
    return value.normalize('NFD').replace(/[̀-ͯ]/g, '').toLowerCase().trim();
  }
}

/** Nombre au format français pour Excel (virgule décimale), vide si absent. */
export function num(value: number | null | undefined): string {
  return value === null || value === undefined ? '' : String(value).replace('.', ',');
}

/** Téléchargement CSV (UTF-8 avec BOM, séparateur « ; » pour Excel en français). */
export function downloadCsv(filename: string, rows: (string | number)[][]): void {
  const escape = (cell: string | number) => {
    const text = String(cell);
    return /[";\n\r]/.test(text) ? `"${text.replace(/"/g, '""')}"` : text;
  };
  const content = '﻿' + rows.map((row) => row.map(escape).join(';')).join('\r\n');
  const url = URL.createObjectURL(new Blob([content], { type: 'text/csv;charset=utf-8' }));
  const link = document.createElement('a');
  link.href = url;
  link.download = filename;
  document.body.append(link);
  link.click();
  link.remove();
  setTimeout(() => URL.revokeObjectURL(url), 0);
}
