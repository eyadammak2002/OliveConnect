import { ChangeDetectionStrategy, Component, computed, input, output } from '@angular/core';
import {
  Bell, Calendar, Check, ChevronRight, CircleCheck, Clock, Cloud, CloudRain, Database, Download, Eye, FileText, Flag,
  Gauge, History, Info, LayoutDashboard, Leaf, LogOut, LucideAngularModule, LucideIconData, Mail, MapPin, Menu, Pause,
  Phone, Play, Plus, RotateCw, Route, Ruler, Scale, Search, Send, Shield, Sprout, TrendingDown, TrendingUp, TriangleAlert,
  Trees, Truck, User, UserX, Users, Wrench, X, ClipboardList,
} from 'lucide-angular';
import { FieldTourStatus, STATUS_TONE, TOUR_STATUS_LABEL } from '../team-leader.model';

const ICONS: Record<string, LucideIconData> = {
  bell: Bell, calendar: Calendar, check: Check, 'chevron-right': ChevronRight, 'circle-check': CircleCheck, clock: Clock,
  cloud: Cloud, 'cloud-rain': CloudRain, database: Database, download: Download, eye: Eye, 'file-text': FileText, flag: Flag,
  gauge: Gauge, history: History, info: Info, dashboard: LayoutDashboard, leaf: Leaf, logout: LogOut, mail: Mail,
  'map-pin': MapPin, menu: Menu, pause: Pause, phone: Phone, play: Play, plus: Plus, resume: RotateCw, route: Route,
  ruler: Ruler, scale: Scale, search: Search, send: Send, shield: Shield, sprout: Sprout, 'trend-down': TrendingDown,
  'trend-up': TrendingUp, alert: TriangleAlert, trees: Trees, truck: Truck, user: User, 'user-x': UserX, users: Users,
  wrench: Wrench, x: X, clipboard: ClipboardList,
};

/** Icône Lucide par nom (voir ICONS). */
@Component({
  selector: 'tl-icon',
  imports: [LucideAngularModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<lucide-icon [img]="icon()" [size]="size()" [strokeWidth]="1.8" aria-hidden="true" />`,
  styles: [':host{display:inline-flex;align-items:center;justify-content:center;flex:none}'],
})
export class TlIcon {
  readonly name = input.required<string>();
  readonly size = input(18);
  readonly icon = computed(() => ICONS[this.name()] ?? Info);
}

/** Pastille colorée + libellé de statut. */
@Component({
  selector: 'tl-status',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<span class="dot" [attr.data-tone]="tone()"></span><span>{{ label() }}</span>`,
  styles: [`
    :host{display:inline-flex;align-items:center;gap:7px;font-size:13px;font-weight:600;white-space:nowrap;color:var(--tl-ink)}
    .dot{width:10px;height:10px;border-radius:50%;flex:none;background:var(--c);box-shadow:0 0 0 3px color-mix(in srgb,var(--c) 22%,transparent)}
    .dot[data-tone=grey]{--c:#94a3b8}.dot[data-tone=blue]{--c:#2563eb}.dot[data-tone=orange]{--c:#f59e0b}
    .dot[data-tone=green]{--c:#16a34a}.dot[data-tone=red]{--c:#dc2626}
  `],
})
export class TlStatus {
  readonly status = input.required<keyof typeof STATUS_TONE>();
  readonly label = input.required<string>();
  readonly tone = computed(() => STATUS_TONE[this.status()]);
}

@Component({
  selector: 'tl-progress',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<div class="bar" role="progressbar" [attr.aria-valuenow]="value()" aria-valuemin="0" aria-valuemax="100"><span [style.width.%]="value()" [attr.data-tone]="tone()"></span></div>
    @if (showLabel()) { <b>{{ value() }} %</b> }`,
  styles: [`
    :host{display:flex;align-items:center;gap:8px;min-width:90px}
    .bar{flex:1;height:8px;border-radius:99px;background:#e8ede6;overflow:hidden}
    span{display:block;height:100%;border-radius:99px;background:#2563eb;transition:width .4s ease}
    span[data-tone=done]{background:#16a34a}span[data-tone=low]{background:#94a3b8}
    b{font-size:12px;min-width:36px;text-align:right}
  `],
})
export class TlProgress {
  readonly value = input.required<number>();
  readonly showLabel = input(true);
  readonly tone = computed(() => (this.value() >= 100 ? 'done' : this.value() === 0 ? 'low' : 'active'));
}

/** Coque de fenêtre modale (fermeture : Échap, clic sur le fond, bouton). */
@Component({
  selector: 'tl-modal',
  imports: [TlIcon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { '(document:keydown.escape)': 'closed.emit()' },
  template: `
    <div class="overlay" (click)="closed.emit()">
      <section class="modal" role="dialog" aria-modal="true" [attr.aria-label]="title()" [class.wide]="wide()" (click)="$event.stopPropagation()">
        <header>
          <div><h2>{{ title() }}</h2>@if (subtitle()) { <p>{{ subtitle() }}</p> }</div>
          <button type="button" class="x" (click)="closed.emit()" aria-label="Fermer"><tl-icon name="x" /></button>
        </header>
        <div class="body"><ng-content /></div>
      </section>
    </div>`,
  styles: [`
    .overlay{position:fixed;inset:0;z-index:1000;background:rgba(15,23,17,.5);display:flex;align-items:flex-end;justify-content:center;padding:0;animation:fade .15s}
    .modal{background:#fff;color:var(--tl-ink);width:100%;max-width:560px;max-height:94vh;display:flex;flex-direction:column;border-radius:18px 18px 0 0;box-shadow:0 24px 60px rgba(0,0,0,.28);animation:up .2s ease}
    .modal.wide{max-width:760px}
    header{display:flex;justify-content:space-between;gap:12px;padding:18px 20px 12px;border-bottom:1px solid var(--tl-line)}
    h2{margin:0;font:700 18px/1.3 var(--tl-font);color:var(--tl-ink)}header p{margin:2px 0 0;font-size:13px;color:var(--tl-soft)}
    .x{border:0;background:transparent;border-radius:8px;width:34px;height:34px;cursor:pointer;color:var(--tl-soft)}.x:hover{background:#f1f5ef}
    .body{padding:16px 20px 20px;overflow:auto}
    @media(min-width:640px){.overlay{align-items:center;padding:24px}.modal{border-radius:16px}}
    @keyframes fade{from{opacity:0}}@keyframes up{from{transform:translateY(24px);opacity:0}}
  `],
})
export class TlModal {
  readonly title = input.required<string>();
  readonly subtitle = input('');
  readonly wide = input(false);
  readonly closed = output<void>();
}

@Component({
  selector: 'tl-empty',
  imports: [TlIcon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<tl-icon [name]="icon()" [size]="28" /><strong>{{ title() }}</strong><p><ng-content /></p>`,
  styles: [`:host{display:flex;flex-direction:column;align-items:center;gap:6px;text-align:center;padding:36px 16px;color:var(--tl-soft)}strong{color:var(--tl-ink)}p{margin:0;font-size:13px;max-width:380px}`],
})
export class TlEmpty {
  readonly icon = input('info');
  readonly title = input.required<string>();
}

/** Frise des statuts d'une tournée : 5 pastilles reliées, le statut courant est mis en avant. */
@Component({
  selector: 'tl-status-flow',
  imports: [TlIcon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <ol class="flow" aria-label="Statut de la tournée">
      @for (s of steps; track s.key) {
        <li [attr.data-tone]="s.tone" [class.on]="!current() || current() === s.key"
            [attr.aria-current]="current() === s.key ? 'step' : null">
          <span class="node"><tl-icon [name]="s.icon" [size]="26" /></span>
          <span class="pill">{{ s.label }}</span>
        </li>
      }
    </ol>`,
  styles: [`
    .flow{list-style:none;margin:0;padding:0;display:grid;grid-template-columns:repeat(5,minmax(0,1fr));position:relative}
    .flow::before{content:'';position:absolute;left:10%;right:10%;top:29px;height:3px;border-radius:2px;background:#d9dde2}
    li{position:relative;display:flex;flex-direction:column;align-items:center;gap:10px;opacity:.38;transition:opacity .2s}
    li.on{opacity:1}
    .node{position:relative;z-index:1;width:58px;height:58px;border-radius:50%;display:grid;place-items:center;color:#fff;background:var(--c);
      box-shadow:0 0 0 5px var(--ring),0 6px 14px color-mix(in srgb,var(--c) 30%,transparent)}
    .pill{padding:5px 12px;border-radius:99px;font-weight:700;font-size:13px;text-align:center;white-space:nowrap;
      background:var(--bg);color:var(--fg);border:1.5px solid var(--bd)}
    li[data-tone=grey]{--c:#6b7078;--ring:#d3d6da;--bg:#ececee;--fg:#3b3f45;--bd:#d3d6da}
    li[data-tone=blue]{--c:#0a6cff;--ring:#cfe2ff;--bg:#e6f0ff;--fg:#1456c8;--bd:#b8d4ff}
    li[data-tone=orange]{--c:#ff9a0a;--ring:#ffe2b8;--bg:#fff0dc;--fg:#b45309;--bd:#ffd49a}
    li[data-tone=green]{--c:#2aa52a;--ring:#cdecce;--bg:#e4f6e4;--fg:#1d7a1d;--bd:#b5e3b5}
    li[data-tone=red]{--c:#f03a2e;--ring:#ffd0cc;--bg:#ffe3e1;--fg:#c4221a;--bd:#ffb9b3}
    @media(max-width:640px){
      .flow::before{top:21px}
      .node{width:42px;height:42px;box-shadow:0 0 0 3px var(--ring)}
      .pill{font-size:10.5px;padding:3px 6px;white-space:normal}
    }
  `],
})
export class TlStatusFlow {
  /** Statut courant ; sans valeur, les 5 étapes sont affichées en pleine couleur (légende). */
  readonly current = input<FieldTourStatus | null>(null);
  protected readonly steps = (['PENDING', 'IN_PROGRESS', 'SUSPENDED', 'COMPLETED', 'INCIDENT'] as FieldTourStatus[]).map((key) => ({
    key,
    tone: STATUS_TONE[key],
    label: TOUR_STATUS_LABEL[key],
    icon: { PENDING: 'clock', IN_PROGRESS: 'play', SUSPENDED: 'pause', COMPLETED: 'check', INCIDENT: 'alert' }[key],
  }));
}
