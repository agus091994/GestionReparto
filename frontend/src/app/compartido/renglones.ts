import { CurrencyPipe } from '@angular/common';
import { Component, input } from '@angular/core';

import { Linea } from '../core/modelos';

/** Ítems de un pedido o una boleta con su total. */
@Component({
  selector: 'app-renglones',
  imports: [CurrencyPipe],
  template: `
    <ul class="lista">
      @for (l of items(); track l.productoId) {
        <li>
          <span class="datos">
            {{ l.producto }}
            <span class="suave">{{ l.cantidad }} x {{ l.precio | currency: 'ARS' : 'symbol-narrow' }}</span>
          </span>
          <span>{{ l.cantidad * l.precio | currency: 'ARS' : 'symbol-narrow' }}</span>
        </li>
      }
      <li>
        <strong>Total</strong>
        <strong>{{ total() | currency: 'ARS' : 'symbol-narrow' }}</strong>
      </li>
    </ul>
  `,
  styles: `
    li { display: flex; justify-content: space-between; align-items: center; gap: 1rem; padding: .7rem 1rem; }
    .datos { display: grid; overflow-wrap: anywhere; }
  `,
})
export class Renglones {
  readonly items = input.required<Linea[]>();
  readonly total = input.required<number>();
}
