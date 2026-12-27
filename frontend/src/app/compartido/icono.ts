import { Component, computed, input } from '@angular/core';

const TRAZOS = {
  camion: 'M3 6h11v10H3z M14 10h4l3 3v3h-7z M7 19a2 2 0 1 0 0-4 2 2 0 0 0 0 4z M17 19a2 2 0 1 0 0-4 2 2 0 0 0 0 4z',
  persona: 'M12 11a4 4 0 1 0 0-8 4 4 0 0 0 0 8z M4 20c0-3.5 3.5-5 8-5s8 1.500 8 5z',
  calendario: 'M4 5h16v16H4z M4 10h16 M8 2v4 M16 2v4',
  caja: 'M7 3h10v4H7z M6 11h12l3 6v4H3v-4z M12 7v4 M3 17h18',
  billete: 'M6 5h16v11H6z M14 13a2.500 2.500 0 1 0 0-5 2.500 2.500 0 0 0 0 5z M2 9v11h16',
  billetera: 'M20 8V4H3v16h17v-4 M12 8h10v8H12z M16 12h.01',
  alerta: 'M12 3 2 20h20z M12 10v4 M12 17h.01',
  flecha: 'm6 9 6 6 6-6',
};

/** Ícono decorativo, del tamaño y color del texto que lo rodea. */
@Component({
  selector: 'app-icono',
  template: `<svg viewBox="0 0 24 24" aria-hidden="true"><path [attr.d]="trazo()" /></svg>`,
  styles: `
    :host { display: inline-flex; flex: none; }
    svg { width: 1.15em; height: 1.15em; fill: none; stroke: currentColor; stroke-width: 2.2; stroke-linecap: round; stroke-linejoin: round; }
  `,
})
export class Icono {
  readonly nombre = input.required<keyof typeof TRAZOS>();
  protected readonly trazo = computed(() => TRAZOS[this.nombre()]);
}
