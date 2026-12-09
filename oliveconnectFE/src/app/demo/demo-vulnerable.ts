// DEMO RAPPORT : failles volontaires pour Semgrep. Jamais fusionné.
export function executer(entree: string): unknown {
  return eval(entree);
}

export function afficher(el: HTMLElement, html: string): void {
  el.innerHTML = html;
}
