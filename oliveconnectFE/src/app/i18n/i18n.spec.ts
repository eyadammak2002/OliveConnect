import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { FR_DICTIONARY } from './dictionaries';
import { EN_DICTIONARY } from './dictionaries-en';
import { I18nService, enumLabel, loadLanguage, locale, translate } from './i18n.service';
import { fmtPercent, fmtTonnes } from '../pages/statistics/stats-format';

function keys(node: unknown, prefix = ''): string[] {
  if (node === null || typeof node !== 'object') return [prefix];
  return Object.entries(node as Record<string, unknown>).flatMap(([k, v]) => keys(v, prefix ? `${prefix}.${k}` : k));
}

function values(node: unknown): string[] {
  if (typeof node === 'string') return [node];
  if (node === null || typeof node !== 'object') return [];
  return Object.values(node as Record<string, unknown>).flatMap(values);
}

describe('Internationalisation', () => {
  let i18n: I18nService;
  let http: HttpTestingController;

  beforeAll(async () => {
    await loadLanguage('en');
  });

  beforeEach(() => {
    localStorage.removeItem('oliveconnect.lang');
    sessionStorage.removeItem('oliveconnect.accessToken');
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    i18n = TestBed.inject(I18nService);
    http = TestBed.inject(HttpTestingController);
    i18n.use('fr', false);
  });

  afterEach(() => {
    i18n.use('fr', false);
    http.verify();
  });

  it('a exactement les mêmes clés en français et en anglais', () => {
    const fr = keys(FR_DICTIONARY).sort();
    const en = keys(EN_DICTIONARY).sort();
    expect(fr.filter((k) => !en.includes(k))).withContext('clés absentes en anglais').toEqual([]);
    expect(en.filter((k) => !fr.includes(k))).withContext('clés absentes en français').toEqual([]);
  });

  it('n’a aucune traduction vide', () => {
    expect(values(FR_DICTIONARY).filter((v) => !v.trim()).length).toBe(0);
    expect(values(EN_DICTIONARY).filter((v) => !v.trim()).length).toBe(0);
  });

  it('change de langue instantanément, avec repli et paramètres', () => {
    expect(translate('common.save')).toBe('Enregistrer');
    i18n.use('en', false);
    expect(translate('common.save')).toBe('Save');
    expect(translate('common.page', { page: 2, pages: 5 })).toBe('Page 2 / 5');
    expect(translate('clé.inconnue')).toBe('clé.inconnue');
    expect(localStorage.getItem('oliveconnect.lang')).toBe('en');
    expect(document.documentElement.lang).toBe('en');
  });

  it('traduit les statuts backend sans modifier les valeurs inconnues', () => {
    expect(enumLabel('requestStatus', 'APPROVED')).toBe('Acceptée, à planifier');
    i18n.use('en', false);
    expect(enumLabel('requestStatus', 'APPROVED')).toBe('Accepted, to schedule');
    expect(enumLabel('tourStatus', 'COMPLETED')).toBe('Completed');
    expect(enumLabel('tourStatus', 'UNKNOWN_VALUE')).toBe('UNKNOWN_VALUE');
    expect(enumLabel('tourStatus', null)).toBe('—');
  });

  it('formate nombres et pourcentages selon la locale, sans changer les valeurs', () => {
    expect(locale()).toBe('fr-FR');
    expect(fmtTonnes(1245.75).replace(/\s/g, ' ')).toBe('1 245,75');
    expect(fmtPercent(12.5)).toBe('12,5 %');
    i18n.use('en', false);
    expect(fmtTonnes(1245.75)).toBe('1,245.75');
    expect(fmtPercent(12.5)).toBe('12.5%');
  });

  it('applique la langue du compte à la connexion, sinon y enregistre le choix courant', () => {
    i18n.syncWithAccount('en');
    expect(i18n.lang()).toBe('en');
    sessionStorage.setItem('oliveconnect.accessToken', 'x');
    i18n.syncWithAccount(null);
    const req = http.expectOne('http://localhost:8080/api/auth/me/language');
    expect(req.request.body).toEqual({ language: 'en' });
    req.flush({});
    sessionStorage.removeItem('oliveconnect.accessToken');
  });

  it('ignore les chemins qui visent le prototype (pas de pollution ni de fuite)', () => {
    for (const key of ['__proto__.toString', 'constructor.name', 'common.__proto__', 'common.constructor', 'prototype.x', 'common.hasOwnProperty']) {
      expect(translate(key)).toBe(key);
    }
    expect(({} as Record<string, unknown>)['polluted']).toBeUndefined();
    expect(translate('common.save')).toBe('Enregistrer');
  });
});
