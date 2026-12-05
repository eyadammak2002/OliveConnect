import { HarvestGranularity } from '../../models/harvest-monitoring.model';
import { InsightSeverity, ReceiptQuality } from '../../models/admin-stats.model';
import { enumLabel, locale } from '../../i18n/i18n.service';

/**
 * Palettes validées (scripts/validate_palette.js du guide dataviz, surface blanche) :
 * - séries / vergers (catégorielle, ordre fixe) : toutes vérifications OK, orange sous 3:1 → libellés visibles ;
 * - statuts de collecte : séparation CVD 6–8 → toujours accompagnés de libellés et d'un liseré entre segments ;
 * - qualité (ordinale) : toutes vérifications OK.
 */
export const SERIES_COLORS = ['#2f7d3c', '#2f74c0', '#e08a1c', '#8a5cc7', '#c2477a'];
export const OTHERS_COLOR = '#9aa79c';
export const STATUS_COLORS = { completed: '#3f8f3a', inProgress: '#e08a1c', planned: '#2f74c0', cancelled: '#a3aba0' } as const;
export const QUALITY_COLORS: Record<ReceiptQuality, string> = {
  EXCELLENT: '#1f6b3a', GOOD: '#9cc45a', AVERAGE: '#c2701c', POOR: '#8f2f4a',
};
/** Niveaux d'utilisation (couleurs de statut, toujours avec un libellé). */
export const LEVEL_COLORS = { ok: '#3f8f3a', high: '#c2701c', saturated: '#b5432f' } as const;
/** Libellés traduits des niveaux d'insight (lus à chaque affichage : suivent la langue courante). */
export const SEVERITY_LABELS: Record<InsightSeverity, string> = {
  get SUCCESS() { return enumLabel('severity', 'SUCCESS'); },
  get INFO() { return enumLabel('severity', 'INFO'); },
  get WARNING() { return enumLabel('severity', 'WARNING'); },
  get CRITICAL() { return enumLabel('severity', 'CRITICAL'); },
};

/* Formats selon la langue courante (fr-FR : « 1 245,75 » ; en-US : « 1,245.75 »), mis en cache par locale. */
const numberFormats = new Map<string, Intl.NumberFormat>();
function nf(options: Intl.NumberFormatOptions): Intl.NumberFormat {
  const key = locale() + JSON.stringify(options);
  let format = numberFormats.get(key);
  if (!format) numberFormats.set(key, format = new Intl.NumberFormat(locale(), options));
  return format;
}
const dateFormats = new Map<string, Intl.DateTimeFormat>();
function df(options: Intl.DateTimeFormatOptions): Intl.DateTimeFormat {
  const key = locale() + JSON.stringify(options);
  let format = dateFormats.get(key);
  if (!format) dateFormats.set(key, format = new Intl.DateTimeFormat(locale(), options));
  return format;
}
/** Suffixe pourcentage typographique : « 12,5 % » en français, « 12.5% » en anglais. */
export function pctSuffix(): string {
  return locale() === 'fr-FR' ? ' %' : '%';
}
const tonnesFormat = { format: (v: number) => nf({ minimumFractionDigits: 0, maximumFractionDigits: 2 }).format(v) };
const oneDecimal = { format: (v: number) => nf({ minimumFractionDigits: 0, maximumFractionDigits: 1 }).format(v) };
const twoDecimals = { format: (v: number) => nf({ minimumFractionDigits: 2, maximumFractionDigits: 2 }).format(v) };
const integer = { format: (v: number) => nf({ maximumFractionDigits: 0 }).format(v) };

export function fmtTonnes(value: number | null | undefined): string {
  return value === null || value === undefined ? '—' : tonnesFormat.format(value);
}

export function fmtInt(value: number | null | undefined): string {
  return value === null || value === undefined ? '—' : integer.format(value);
}

export function fmtPercent(value: number | null | undefined): string {
  return value === null || value === undefined ? '—' : `${oneDecimal.format(value)}${pctSuffix()}`;
}

export function fmtAcidity(value: number | null | undefined): string {
  return value === null || value === undefined ? '—' : `${twoDecimals.format(value)}${pctSuffix()}`;
}

/** Variation signée (« +12,5 % », « −3 % ») ; null : non comparable. */
export function fmtSigned(value: number | null | undefined, unit = ' %', digits = 1): string {
  if (value === null || value === undefined) return '—';
  const abs = nf({ maximumFractionDigits: digits }).format(Math.abs(value));
  const suffix = unit === ' %' ? pctSuffix() : unit === ' pt' && locale() !== 'fr-FR' ? ' pts' : unit;
  return `${value > 0 ? '+' : value < 0 ? '−' : ''}${abs}${suffix}`;
}

export function fmtDuration(minutes: number | null | undefined): string {
  if (minutes === null || minutes === undefined) return '—';
  const total = Math.round(minutes);
  if (total < 60) return `${total} min`;
  const rest = total % 60;
  return rest ? `${Math.floor(total / 60)} h ${rest.toString().padStart(2, '0')}` : `${Math.floor(total / 60)} h`;
}

export function parseDay(value: string): Date {
  return new Date(`${value}T00:00:00Z`);
}

const dayLong = { format: (d: Date) => df({ day: 'numeric', month: 'long', year: 'numeric', timeZone: 'UTC' }).format(d) };
const dayShort = { format: (d: Date) => df({ day: 'numeric', month: 'short', timeZone: 'UTC' }).format(d) };
const monthShort = { format: (d: Date) => df({ month: 'short', year: '2-digit', timeZone: 'UTC' }).format(d) };
const monthLong = { format: (d: Date) => df({ month: 'long', year: 'numeric', timeZone: 'UTC' }).format(d) };

export function fmtDay(value: string | null | undefined): string {
  return value ? dayLong.format(parseDay(value)) : '—';
}

export function fmtDayShort(value: string): string {
  return dayShort.format(parseDay(value));
}

/** Libellé d'un intervalle [from, to] selon la granularité (axe court ou infobulle longue). */
export function bucketLabel(from: string, to: string, granularity: HarvestGranularity, long = false): string {
  if (granularity === 'MONTH') return (long ? monthLong : monthShort).format(parseDay(from));
  if (granularity === 'DAY' || !long) return long ? dayLong.format(parseDay(from)) : dayShort.format(parseDay(from));
  return from === to ? dayLong.format(parseDay(from)) : `${dayShort.format(parseDay(from))} – ${dayLong.format(parseDay(to))}`;
}

/** Maximum d'axe « rond » (1, 2, 2,5, 5 × 10^n) au-dessus de la plus grande valeur. */
export function niceMax(value: number): number {
  if (!(value > 0)) return 1;
  const power = 10 ** Math.floor(Math.log10(value));
  const step = [1, 1.2, 1.5, 2, 2.5, 3, 4, 5, 6, 8, 10].find((m) => m * power >= value * 1.04) ?? 10;
  return step * power;
}

export function trendDirection(value: number | null | undefined): 'up' | 'down' | 'flat' | 'na' {
  if (value === null || value === undefined) return 'na';
  return value > 0 ? 'up' : value < 0 ? 'down' : 'flat';
}

/** Chemin SVG d'une ligne (points nuls ignorés : rupture de tracé). */
export function linePath(points: ({ x: number; y: number } | null)[]): string {
  let path = '';
  let pen = false;
  for (const point of points) {
    if (!point) { pen = false; continue; }
    path += `${pen ? 'L' : 'M'}${point.x.toFixed(1)} ${point.y.toFixed(1)} `;
    pen = true;
  }
  return path.trim();
}
