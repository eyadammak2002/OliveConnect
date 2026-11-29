import { Injectable, signal } from '@angular/core';

/** Terme saisi dans la barre de recherche du header, partagé avec la page affichée. */
@Injectable({ providedIn: 'root' })
export class HeaderSearchService {
  readonly query = signal('');
}
