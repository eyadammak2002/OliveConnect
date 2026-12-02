import { Pipe, PipeTransform } from '@angular/core';
import { formatDate, formatNumber, formatPercent } from '@angular/common';
import { enumLabel, lang, locale, translate } from './i18n.service';

/**
 * Pipes impurs : ils lisent la langue courante (signal) et se réévaluent à chaque détection de changement,
 * ce qui met à jour l'affichage instantanément lors d'un changement de langue (recherche de clé peu coûteuse).
 */

/** `{{ 'nav.dashboard' | t }}` ou `{{ 'stats.count' | t: { count: n } }}`. */
@Pipe({ name: 't', pure: false })
export class TranslatePipe implements PipeTransform {
  transform(key: string | null | undefined, params?: Record<string, string | number | null | undefined>): string {
    return key ? translate(key, params) : '';
  }
}

/** `{{ status | tenum: 'requestStatus' }}` : libellé d'une valeur d'énumération backend. */
@Pipe({ name: 'tenum', pure: false })
export class TranslateEnumPipe implements PipeTransform {
  transform(value: string | null | undefined, group: string, fallback = '—'): string {
    return enumLabel(group, value, fallback);
  }
}

/** Date formatée selon la langue : mêmes formats que le pipe `date` d'Angular. */
@Pipe({ name: 'ldate', pure: false })
export class LocaleDatePipe implements PipeTransform {
  transform(value: string | number | Date | null | undefined, format = 'mediumDate', timezone?: string): string {
    if (value === null || value === undefined || value === '') return '';
    lang();
    return formatDate(value, format, locale(), timezone);
  }
}

/** Nombre formaté selon la langue (1 245,75 / 1,245.75) : mêmes formats que le pipe `number`. */
@Pipe({ name: 'lnumber', pure: false })
export class LocaleNumberPipe implements PipeTransform {
  transform(value: number | string | null | undefined, digitsInfo?: string): string {
    if (value === null || value === undefined || value === '') return '';
    const n = typeof value === 'number' ? value : Number(value);
    return Number.isFinite(n) ? formatNumber(n, locale(), digitsInfo) : String(value);
  }
}

/** Pourcentage selon la langue (valeur 0–1, comme le pipe `percent`). */
@Pipe({ name: 'lpercent', pure: false })
export class LocalePercentPipe implements PipeTransform {
  transform(value: number | null | undefined, digitsInfo?: string): string {
    return value === null || value === undefined ? '' : formatPercent(value, locale(), digitsInfo);
  }
}

/** Ensemble à importer dans les composants autonomes. */
export const I18N_PIPES = [TranslatePipe, TranslateEnumPipe, LocaleDatePipe, LocaleNumberPipe, LocalePercentPipe] as const;
