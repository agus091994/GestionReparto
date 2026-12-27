import { Component, model } from '@angular/core';

import { MedioPago } from '../core/modelos';

export const MEDIOS: Record<MedioPago, string> = { EFECTIVO: 'Efectivo', ELECTRONICO: 'Electrónico' };

/** Con qué pagó. No viene elegido, para que el control de caja no dependa de un descuido. */
@Component({
  selector: 'app-medio-pago',
  template: `
    <span id="medio">Pagó con</span>
    <div role="group" aria-labelledby="medio">
      <button type="button" [attr.aria-pressed]="medio() === 'EFECTIVO'" (click)="medio.set('EFECTIVO')">Efectivo</button>
      <button type="button" [attr.aria-pressed]="medio() === 'ELECTRONICO'" (click)="medio.set('ELECTRONICO')">Electrónico</button>
    </div>
    <small class="suave">Electrónico: transferencia, QR o tarjeta.</small>
  `,
  styles: `
    :host { display: grid; gap: .3rem; }
    span { font-weight: 600; }
    div { display: grid; grid-template-columns: 1fr 1fr; gap: .5rem; }
    button { min-height: var(--toque); border: 1px solid var(--borde-campo); border-radius: var(--radio); background: var(--panel); color: inherit; font: inherit; cursor: pointer; }
    button[aria-pressed='true'] { border-color: var(--primario); background: var(--primario); color: #fff; font-weight: 700; }
  `,
})
export class SelectorMedio {
  readonly medio = model.required<MedioPago | null>();
}
