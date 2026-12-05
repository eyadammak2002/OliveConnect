import { Component, ElementRef, HostListener, inject, input, signal } from '@angular/core';
import { I18nService, Lang } from './i18n.service';
import { TranslatePipe } from './i18n.pipes';

/** Sélecteur de langue global (en-tête de chaque espace et pages publiques). */
@Component({
  selector: 'app-language-switcher',
  imports: [TranslatePipe],
  template: `
    <div class="lang" [class.compact]="compact()" [class.dark]="tone() === 'dark'">
      <button type="button" class="lang-trigger" (click)="open.set(!open())" [attr.aria-expanded]="open()" aria-haspopup="listbox"
              [attr.aria-label]="'i18n.switcherLabel' | t" [title]="'i18n.switcherLabel' | t">
        <svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="12" cy="12" r="9"/><path d="M3 12h18M12 3c2.5 2.6 3.8 5.6 3.8 9s-1.3 6.4-3.8 9c-2.5-2.6-3.8-5.6-3.8-9S9.5 5.6 12 3Z"/></svg>
        @if (!compact()) { <span>{{ i18n.current().label }}</span> } @else { <span class="code">{{ i18n.current().code }}</span> }
        <svg class="chev" viewBox="0 0 24 24" aria-hidden="true"><path d="m7 10 5 5 5-5"/></svg>
      </button>
      @if (open()) {
        <ul class="lang-menu" role="listbox" [attr.aria-label]="'i18n.switcherLabel' | t">
          @for (l of i18n.languages; track l.code) {
            <li>
              <button type="button" role="option" [attr.aria-selected]="l.code === i18n.lang()" [class.on]="l.code === i18n.lang()"
                      [attr.lang]="l.code" (click)="choose(l.code)">
                <span class="flag" aria-hidden="true">{{ l.flag }}</span><span>{{ l.label }}</span>
                @if (l.code === i18n.lang()) { <svg class="check" viewBox="0 0 24 24" aria-hidden="true"><path d="m5 12 5 5 9-10"/></svg> }
              </button>
            </li>
          }
        </ul>
      }
    </div>
  `,
  styles: [`
    :host { display: inline-flex; }
    .lang { position: relative; }
    .lang-trigger { display: inline-flex; align-items: center; gap: 7px; min-height: 38px; padding: 0 12px; border: 1px solid #dfe7d8; border-radius: 999px;
      background: #fff; color: #174d2b; cursor: pointer; font: inherit; font-size: 13px; font-weight: 700; white-space: nowrap; }
    .lang-trigger:hover { background: #f3f8ee; }
    .lang-trigger:focus-visible { outline: 2px solid #6e963f; outline-offset: 2px; }
    .lang-trigger svg { width: 17px; height: 17px; fill: none; stroke: currentColor; stroke-width: 1.8; stroke-linecap: round; stroke-linejoin: round; }
    .lang-trigger .chev { width: 13px; height: 13px; opacity: .7; }
    .code { text-transform: uppercase; }
    .dark .lang-trigger { border-color: rgba(255, 255, 255, .25); background: rgba(255, 255, 255, .08); color: #fff; }
    .dark .lang-trigger:hover { background: rgba(255, 255, 255, .16); }
    .lang-menu { position: absolute; top: calc(100% + 6px); right: 0; z-index: 200; display: grid; min-width: 168px; margin: 0; padding: 6px;
      border: 1px solid #e3eadc; border-radius: 12px; background: #fff; box-shadow: 0 14px 30px rgba(20, 40, 25, .18); list-style: none; }
    .lang-menu button { display: flex; width: 100%; align-items: center; gap: 9px; padding: 9px 11px; border: 0; border-radius: 8px;
      background: transparent; color: #26372c; cursor: pointer; font: inherit; font-size: 13.5px; text-align: left; }
    .lang-menu button:hover, .lang-menu button.on { background: #eef5e7; color: #174d2b; }
    .lang-menu button.on { font-weight: 700; }
    .flag { font-size: 16px; line-height: 1; }
    .check { width: 15px; height: 15px; margin-left: auto; fill: none; stroke: #3f8f3a; stroke-width: 2.4; stroke-linecap: round; stroke-linejoin: round; }
  `],
})
export class LanguageSwitcher {
  readonly i18n = inject(I18nService);
  private readonly host = inject(ElementRef<HTMLElement>);
  readonly compact = input(false);
  readonly tone = input<'light' | 'dark'>('light');
  readonly open = signal(false);

  choose(code: Lang): void {
    this.i18n.use(code);
    this.open.set(false);
  }

  @HostListener('document:click', ['$event'])
  onDocumentClick(event: MouseEvent): void {
    if (this.open() && !this.host.nativeElement.contains(event.target as Node)) this.open.set(false);
  }

  @HostListener('document:keydown.escape')
  close(): void {
    this.open.set(false);
  }
}
