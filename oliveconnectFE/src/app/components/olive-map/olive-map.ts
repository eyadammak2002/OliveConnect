import * as L from 'leaflet';
import { LucideIconData, MapPin } from 'lucide-angular';
import { onLanguageChange, translate } from '../../i18n/i18n.service';

/**
 * Socle commun des cartes OliveConnect (style de la Supervision des collectes) :
 * imagerie satellite Esri éclaircie, plan OpenStreetMap, noms de lieux en option,
 * contrôles blancs arrondis, marqueurs à pictogramme et popups structurées.
 *
 * Tout le style est scopé sous la classe `.oc-map` (voir src/styles/olive-map.css), ajoutée
 * uniquement par createOliveMap : la carte du tableau de bord et celle de la page d'accueil
 * publique ne l'utilisent pas et restent inchangées.
 */

/** Teintes partagées : même signification d'une carte à l'autre. */
export const OC_MAP_COLORS = {
  green: '#3f8f3a',
  orange: '#ee8a1c',
  blue: '#2f74c0',
  red: '#c0392b',
  grey: '#7b8288',
  forest: '#164d32',
  violet: '#7c3aed',
} as const;

export type OliveBaseLayer = 'SATELLITE' | 'PLAN';

export interface OliveMapOptions {
  center: L.LatLngExpression;
  zoom: number;
  /** Molette : désactivée par défaut (la page défile), comme la carte de référence. */
  scrollWheelZoom?: boolean;
  /** Bouton « Recentrer » sous le zoom : n'est ajouté que si une action réelle est fournie. */
  recenter?: { title: string | (() => string); onClick: () => void };
}

const SVG_NS = 'http://www.w3.org/2000/svg';

/** Pictogramme Lucide rendu en SVG DOM (aucune chaîne HTML). */
export function lucideSvg(icon: LucideIconData, size = 18, strokeWidth = 2): SVGSVGElement {
  const svg = document.createElementNS(SVG_NS, 'svg');
  const attributes: Record<string, string> = {
    viewBox: '0 0 24 24', width: String(size), height: String(size), fill: 'none', stroke: 'currentColor',
    'stroke-width': String(strokeWidth), 'stroke-linecap': 'round', 'stroke-linejoin': 'round', 'aria-hidden': 'true',
  };
  Object.entries(attributes).forEach(([name, value]) => svg.setAttribute(name, value));
  for (const [tag, attrs] of icon as unknown as [string, Record<string, string | number>][]) {
    const child = document.createElementNS(SVG_NS, tag);
    Object.entries(attrs).forEach(([name, value]) => { if (name !== 'key') child.setAttribute(name, String(value)); });
    svg.append(child);
  }
  return svg;
}

function el<K extends keyof HTMLElementTagNameMap>(tag: K, className = '', text?: string): HTMLElementTagNameMap[K] {
  const node = document.createElement(tag);
  if (className) node.className = className;
  if (text !== undefined) node.textContent = text;
  return node;
}

/** Crée une carte Leaflet au style OliveConnect commun. La carte se nettoie seule à `map.remove()`. */
export function createOliveMap(element: HTMLElement, options: OliveMapOptions): L.Map {
  element.classList.add('oc-map');
  const map = L.map(element, {
    center: options.center,
    zoom: options.zoom,
    zoomControl: false,
    scrollWheelZoom: options.scrollWheelZoom ?? false,
    maxZoom: 19,
  });

  // Imagerie Esri World Imagery (sans clé, attribution obligatoire), éclaircie en CSS ; plan OSM en option.
  const baseLayers: Record<OliveBaseLayer, L.TileLayer> = {
    SATELLITE: L.tileLayer('https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}', {
      maxZoom: 19,
      maxNativeZoom: 18,
      className: 'oc-tiles-satellite',
      attribution: translate('map.attrEsri'),
    }),
    PLAN: L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
      maxZoom: 19,
      className: 'oc-tiles-plan',
      attribution: translate('map.attrOsm'),
    }),
  };
  const labelsLayer = L.tileLayer('https://server.arcgisonline.com/ArcGIS/rest/services/Reference/World_Boundaries_and_Places/MapServer/tile/{z}/{y}/{x}', {
    maxZoom: 19,
    maxNativeZoom: 18,
    className: 'oc-tiles-labels',
    attribution: translate('map.attrLabels'),
  });
  let current: OliveBaseLayer = 'SATELLITE';
  baseLayers.SATELLITE.addTo(map);

  // Sélecteur de fond : Satellite / Plan, puis noms de lieux en surimpression.
  const buttons: Partial<Record<OliveBaseLayer | 'LABELS', HTMLButtonElement>> = {};
  const sync = (): void => {
    (['SATELLITE', 'PLAN'] as OliveBaseLayer[]).forEach((layer) => {
      buttons[layer]?.classList.toggle('on', layer === current);
      buttons[layer]?.setAttribute('aria-pressed', String(layer === current));
    });
    const labelsOn = map.hasLayer(labelsLayer);
    buttons.LABELS?.classList.toggle('on', labelsOn);
    buttons.LABELS?.setAttribute('aria-pressed', String(labelsOn));
  };
  const setBase = (layer: OliveBaseLayer): void => {
    if (layer === current) return;
    map.removeLayer(baseLayers[current]);
    baseLayers[layer].addTo(map);
    current = layer;
    // Les noms restent au-dessus du nouveau fond.
    if (map.hasLayer(labelsLayer)) labelsLayer.bringToFront();
    sync();
  };
  const layerControl = new L.Control({ position: 'topright' });
  layerControl.onAdd = () => {
    const bar = L.DomUtil.create('div', 'oc-layers');
    bar.setAttribute('role', 'group');
    bar.setAttribute('aria-label', translate('map.baseLayer'));
    const make = (key: OliveBaseLayer | 'LABELS', textKey: string, onClick: () => void): void => {
      const button = L.DomUtil.create('button', '', bar) as HTMLButtonElement;
      button.type = 'button';
      button.dataset['i18n'] = textKey;
      button.textContent = translate(textKey);
      L.DomEvent.on(button, 'click', (event) => { L.DomEvent.stop(event); onClick(); });
      buttons[key] = button;
    };
    make('SATELLITE', 'map.satellite', () => setBase('SATELLITE'));
    make('PLAN', 'map.plan', () => setBase('PLAN'));
    L.DomUtil.create('span', 'oc-layers-sep', bar);
    make('LABELS', 'map.names', () => {
      if (map.hasLayer(labelsLayer)) map.removeLayer(labelsLayer);
      else labelsLayer.addTo(map);
      sync();
    });
    buttons.LABELS!.title = translate('map.showNames');
    L.DomEvent.disableClickPropagation(bar);
    L.DomEvent.disableScrollPropagation(bar);
    sync();
    return bar;
  };
  layerControl.addTo(map);

  L.control.zoom({ position: 'bottomright', zoomInTitle: translate('map.zoomIn'), zoomOutTitle: translate('map.zoomOut') }).addTo(map);

  if (options.recenter) {
    const { title: titleOption, onClick } = options.recenter;
    const title = typeof titleOption === 'function' ? titleOption() : titleOption;
    const recenter = new L.Control({ position: 'bottomright' });
    recenter.onAdd = () => {
      const bar = L.DomUtil.create('div', 'leaflet-bar oc-recenter');
      const button = L.DomUtil.create('a', '', bar);
      button.href = '#';
      button.title = title;
      button.classList.add('oc-recenter-btn');
      button.setAttribute('role', 'button');
      button.setAttribute('aria-label', title);
      button.append(lucideSvg(MapPin, 18, 2));
      L.DomEvent.disableClickPropagation(bar);
      L.DomEvent.on(button, 'click', (event) => { L.DomEvent.preventDefault(event); onClick(); });
      return bar;
    };
    recenter.addTo(map);
  }

  // Changement de langue : libellés des contrôles et attributions mis à jour sans recréer la carte.
  const tiles: [L.TileLayer, string][] = [[baseLayers.SATELLITE, 'map.attrEsri'], [baseLayers.PLAN, 'map.attrOsm'], [labelsLayer, 'map.attrLabels']];
  const stopListening = onLanguageChange(() => {
    const container = map.getContainer();
    container.querySelectorAll<HTMLElement>('.oc-layers [data-i18n]').forEach((node) => { node.textContent = translate(node.dataset['i18n']!); });
    container.querySelector('.oc-layers')?.setAttribute('aria-label', translate('map.baseLayer'));
    if (buttons.LABELS) buttons.LABELS.title = translate('map.showNames');
    container.querySelector('.leaflet-control-zoom-in')?.setAttribute('title', translate('map.zoomIn'));
    container.querySelector('.leaflet-control-zoom-out')?.setAttribute('title', translate('map.zoomOut'));
    const recenterTitle = options.recenter?.title;
    if (typeof recenterTitle === 'function') {
      const button = container.querySelector('.oc-recenter-btn');
      button?.setAttribute('title', recenterTitle());
      button?.setAttribute('aria-label', recenterTitle());
    }
    for (const [layer, key] of tiles) {
      const previous = layer.options.attribution;
      layer.options.attribution = translate(key);
      if (map.hasLayer(layer) && map.attributionControl) {
        if (previous) map.attributionControl.removeAttribution(previous);
        map.attributionControl.addAttribution(layer.options.attribution);
      }
    }
  });
  map.on('unload', stopListening);

  // La carte suit la taille réelle de son conteneur (grille, sidebar repliée, onglets…).
  if (typeof ResizeObserver !== 'undefined') {
    const observer = new ResizeObserver(() => map.invalidateSize({ pan: false }));
    observer.observe(element);
    map.on('unload', () => observer.disconnect());
  }
  return map;
}

export interface OcMarkerOptions {
  color: string;
  /** Pictogramme Lucide, ou texte court (numéro d'étape, lettre). */
  icon?: LucideIconData;
  text?: string;
  size?: number;
  shape?: 'round' | 'square';
  /** Halo animé discret (élément en cours). */
  pulse?: boolean;
  /** Pastille de compteur en haut à droite. */
  badge?: string | number;
}

/** Marqueur pastille : bordure blanche, ombre, pictogramme blanc, léger zoom au survol. */
export function ocMarkerIcon(options: OcMarkerOptions): L.DivIcon {
  const size = options.size ?? 36;
  const pin = el('span', 'oc-marker');
  pin.style.setProperty('--oc-marker-color', options.color);
  pin.style.width = pin.style.height = `${size}px`;
  if (options.shape === 'square') pin.classList.add('square');
  if (options.pulse) pin.classList.add('pulse');
  if (options.icon) pin.append(lucideSvg(options.icon, Math.round(size * 0.47), 2.3));
  else if (options.text !== undefined) pin.append(el('span', 'oc-marker-text', options.text));
  if (options.badge !== undefined) pin.append(el('b', 'oc-marker-badge', String(options.badge)));
  const half = size / 2;
  return L.divIcon({
    className: 'oc-marker-icon',
    html: pin,
    iconSize: [size, size],
    iconAnchor: [half, half],
    popupAnchor: [0, -half - 2],
    tooltipAnchor: [half, 0],
  });
}

export interface OcPopupRow { icon?: LucideIconData; label: string; value: string }
export interface OcPopupSpec {
  kicker?: string;
  title: string;
  subtitle?: string;
  color: string;
  icon?: LucideIconData;
  badge?: { label: string; color: string };
  /** Donnée mise en évidence (quantité, température…). */
  highlight?: { icon?: LucideIconData; value: string; label?: string; note?: string };
  rows?: OcPopupRow[];
  /** Note de bas de popup (alertes, message). */
  footer?: string;
}

/** Options Leaflet à passer à bindPopup avec ocPopup(). */
export const OC_POPUP_OPTIONS: L.PopupOptions = {
  className: 'oc-popup-wrapper', minWidth: 230, maxWidth: 300, autoPanPadding: [28, 28],
};

/**
 * Popup construite en DOM (textContent uniquement : aucune donnée injectée en HTML).
 * N'affiche que ce qui est fourni ; les lignes sans valeur sont à omettre par l'appelant.
 */
export function ocPopup(spec: OcPopupSpec): HTMLElement {
  const root = el('div', 'oc-popup');
  const head = el('div', 'oc-popup-head');
  const icon = el('span', 'oc-popup-icon');
  icon.style.background = spec.color;
  icon.append(lucideSvg(spec.icon ?? MapPin, 18, 2.2));
  const titles = el('div', 'oc-popup-titles');
  if (spec.kicker) titles.append(el('span', 'oc-popup-kicker', spec.kicker));
  titles.append(el('span', 'oc-popup-title', spec.title));
  if (spec.subtitle) titles.append(el('span', 'oc-popup-sub', spec.subtitle));
  head.append(icon, titles);
  root.append(head);

  const body = el('div', 'oc-popup-body');
  if (spec.badge) {
    const badge = el('span', 'oc-popup-badge', spec.badge.label);
    badge.style.setProperty('--oc-badge-color', spec.badge.color);
    body.append(badge);
  }
  if (spec.highlight) {
    const qty = el('div', 'oc-popup-qty');
    if (spec.highlight.icon) qty.append(lucideSvg(spec.highlight.icon, 18, 2));
    const text = el('div');
    text.append(el('b', '', spec.highlight.value));
    if (spec.highlight.label) text.append(el('span', '', spec.highlight.label));
    if (spec.highlight.note) text.append(el('span', 'oc-popup-note', spec.highlight.note));
    qty.append(text);
    body.append(qty);
  }
  if (spec.rows?.length) {
    const list = el('ul', 'oc-popup-rows');
    for (const row of spec.rows) {
      const item = el('li');
      item.append(row.icon ? lucideSvg(row.icon, 14, 2) : el('span'), el('span', 'oc-popup-label', row.label),
        el('span', 'oc-popup-value', row.value));
      list.append(item);
    }
    body.append(list);
  }
  if (spec.footer) body.append(el('div', 'oc-popup-footer', spec.footer));
  if (body.childElementCount) root.append(body);
  return root;
}
