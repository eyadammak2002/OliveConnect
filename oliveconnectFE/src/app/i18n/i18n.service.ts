import { Injectable, computed, inject, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { registerLocaleData } from '@angular/common';
import localeFr from '@angular/common/locales/fr';

// Formats français (fr-FR) pour ldate / lnumber / lpercent et Intl ; en-US est intégré à Angular.
registerLocaleData(localeFr, 'fr-FR');
import { Dictionary, FR_DICTIONARY } from './dictionaries';
import { API_BASE_URL } from '../api.config';

/**
 * Internationalisation d'OliveConnect (français par défaut, anglais).
 *
 * - La langue courante est un signal : tout texte lu via {@link translate}, le pipe `t` ou les pipes de format
 *   (`ldate`, `lnumber`) se met à jour instantanément, sans rechargement ni perte d'état (route, filtres, saisies).
 * - Persistance : navigateur (localStorage) pour tous, et compte utilisateur (PUT /api/auth/me/language) une fois connecté.
 *   Règle à la connexion : la langue enregistrée sur le compte l'emporte ; à défaut, le choix courant y est enregistré.
 * - Clé manquante : repli sur le français, puis sur la clé elle-même (jamais de texte vide).
 * - Le dictionnaire anglais est chargé à la demande (chunk séparé) ; d'ici là, le français sert de repli.
 */
export type Lang = 'fr' | 'en';

export const LANGUAGES: { code: Lang; label: string; flag: string; locale: string }[] = [
  { code: 'fr', label: 'Français', flag: '🇫🇷', locale: 'fr-FR' },
  { code: 'en', label: 'English', flag: '🇬🇧', locale: 'en-US' },
];

const STORAGE_KEY = 'oliveconnect.lang';
const API = `${API_BASE_URL}/api/auth/me/language`;

function initialLanguage(): Lang {
  try {
    const stored = localStorage.getItem(STORAGE_KEY);
    if (stored === 'fr' || stored === 'en') return stored;
  } catch { /* stockage indisponible : langue par défaut */ }
  return 'fr';
}

/** Langue courante (module) : lisible par les fonctions de format hors injection, de façon réactive. */
const currentLang = signal<Lang>(initialLanguage());

/** Dictionnaires disponibles : le français dès le démarrage, l'anglais une fois chargé (signal : l'affichage suit). */
const dictionaries = signal<Partial<Record<Lang, Dictionary>>>({ fr: FR_DICTIONARY });
let englishLoading: Promise<void> | null = null;

/** Charge le dictionnaire de {@code code} s'il ne l'est pas encore (le français est toujours présent). */
export function loadLanguage(code: Lang): Promise<void> {
  if (code === 'fr' || dictionaries().en) return Promise.resolve();
  englishLoading ??= import('./dictionaries-en')
    .then((module) => dictionaries.update((current) => ({ ...current, en: module.EN_DICTIONARY })))
    .catch(() => { englishLoading = null; });
  return englishLoading;
}

function activeDictionary(): Dictionary {
  return dictionaries()[currentLang()] ?? FR_DICTIONARY;
}

const listeners = new Set<(code: Lang) => void>();

/** Abonnement hors Angular (ex. contrôles Leaflet construits en DOM) ; renvoie la fonction de désabonnement. */
export function onLanguageChange(listener: (code: Lang) => void): () => void {
  listeners.add(listener);
  return () => listeners.delete(listener);
}

export function lang(): Lang {
  return currentLang();
}

/** Locale BCP 47 de la langue courante (fr-FR, en-US) pour Intl et les pipes de format. */
export function locale(): string {
  return currentLang() === 'en' ? 'en-US' : 'fr-FR';
}

/** Segments de chemin interdits : ils atteindraient le prototype d'Object au lieu d'une entrée du dictionnaire. */
const FORBIDDEN_KEY_PARTS = new Set(['__proto__', 'constructor', 'prototype']);

function lookup(dict: Dictionary, key: string): string | undefined {
  let node: unknown = dict;
  for (const part of key.split('.')) {
    if (FORBIDDEN_KEY_PARTS.has(part)) return undefined;
    if (node === null || typeof node !== 'object') return undefined;
    // Propriété propre uniquement : jamais de remontée dans la chaîne de prototypes.
    if (!Object.prototype.hasOwnProperty.call(node, part)) return undefined;
    // Lecture seule d'une propriété propre, après filtrage de __proto__/constructor/prototype : aucune écriture, donc pas de pollution.
    // nosemgrep: javascript.lang.security.audit.prototype-pollution.prototype-pollution-loop.prototype-pollution-loop
    node = (node as Record<string, unknown>)[part];
  }
  return typeof node === 'string' ? node : undefined;
}

/**
 * Texte traduit de {@code key} ; {@code params} remplace les jetons {nom}. Pluriel simple : une valeur
 * « un|plusieurs » choisit la forme selon {@code params.count} (1 ou moins : première forme).
 */
export function translate(key: string, params?: Record<string, string | number | null | undefined>): string {
  let text = lookup(activeDictionary(), key) ?? lookup(FR_DICTIONARY, key) ?? key;
  if (text.includes('|') && params && 'count' in params) {
    const [one, many] = text.split('|');
    text = Math.abs(Number(params['count'] ?? 0)) > 1 ? many : one;
  }
  if (params) {
    text = text.replace(/\{(\w+)\}/g, (match, name: string) => {
      const value = params[name];
      if (value === null || value === undefined) return match;
      return typeof value === 'number' ? value.toLocaleString(locale()) : value;
    });
  }
  return text;
}

/** Libellé d'une valeur d'énumération backend (statut, rôle, catégorie…) ; valeur brute si inconnue. */
export function enumLabel(group: string, value: string | null | undefined, fallback = '—'): string {
  if (value === null || value === undefined || value === '') return fallback;
  const key = `enums.${group}.${value}`;
  const text = lookup(activeDictionary(), key) ?? lookup(FR_DICTIONARY, key);
  return text ?? value;
}

/** Existence d'une clé (utile pour les libellés optionnels). */
export function hasKey(key: string): boolean {
  return lookup(FR_DICTIONARY, key) !== undefined;
}

@Injectable({ providedIn: 'root' })
export class I18nService {
  private readonly http = inject(HttpClient);
  readonly lang = currentLang.asReadonly();
  readonly locale = computed(() => (this.lang() === 'en' ? 'en-US' : 'fr-FR'));
  readonly current = computed(() => LANGUAGES.find((l) => l.code === this.lang())!);
  readonly languages = LANGUAGES;

  constructor() {
    this.applyDocument(currentLang());
  }

  t(key: string, params?: Record<string, string | number | null | undefined>): string {
    return translate(key, params);
  }

  enum(group: string, value: string | null | undefined, fallback = '—'): string {
    return enumLabel(group, value, fallback);
  }

  /** Change la langue immédiatement ; {@code saveToAccount} enregistre aussi la préférence du compte connecté. */
  use(code: Lang, saveToAccount = true): void {
    if (code !== 'fr' && code !== 'en') return;
    const changed = code !== currentLang();
    void loadLanguage(code);
    currentLang.set(code);
    if (changed) listeners.forEach((listener) => listener(code));
    try { localStorage.setItem(STORAGE_KEY, code); } catch { /* navigation privée */ }
    this.applyDocument(code);
    if (saveToAccount && this.isAuthenticated()) this.saveToAccount(code);
  }

  /** À la connexion : la préférence du compte l'emporte ; sinon le choix courant est enregistré sur le compte. */
  syncWithAccount(accountLanguage: string | null | undefined): void {
    if (accountLanguage === 'fr' || accountLanguage === 'en') {
      if (accountLanguage !== currentLang()) this.use(accountLanguage, false);
    } else {
      this.saveToAccount(currentLang());
    }
  }

  private saveToAccount(code: Lang): void {
    this.http.put(API, { language: code }).subscribe({ error: () => { /* préférence locale conservée */ } });
  }

  private isAuthenticated(): boolean {
    try { return !!sessionStorage.getItem('oliveconnect.accessToken'); } catch { return false; }
  }

  private applyDocument(code: Lang): void {
    if (typeof document !== 'undefined') document.documentElement.lang = code;
  }
}
