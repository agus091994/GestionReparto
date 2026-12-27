import { HttpClient } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';

import { Pesos } from '../compartido/pesos';
import { mensajeError } from '../core/errores';
import { ControlDia } from '../core/modelos';

/** Cuánto vendió y cobró hoy el vendedor, y con qué le pagaron. */
@Component({
  selector: 'app-control-dia',
  imports: [Pesos, RouterLink],
  template: `
    <h2>Control de hoy</h2>
    @if (control(); as c) {
      <div class="numeros">
        <a routerLink="/ventas">
          <span>Vendí</span>
          <strong>{{ c.vendido | pesos }}</strong>
          <span>{{ c.ventas }} {{ c.ventas === 1 ? 'venta' : 'ventas' }}</span>
        </a>
        <a routerLink="/cobros">
          <span>Cobré</span>
          <strong>{{ c.cobrado | pesos }}</strong>
          <span>Incluye deudas anteriores</span>
        </a>
        <div class="medio"><span>Efectivo</span><strong>{{ c.efectivo | pesos }}</strong></div>
        <div class="medio"><span>Electrónico</span><strong>{{ c.electronico | pesos }}</strong></div>
      </div>
      @if (c.sinIndicar) {
        <p class="suave">Además hay {{ c.sinIndicar | pesos }} cobrados sin indicar si fue efectivo o electrónico.</p>
      }
    } @else if (error()) {
      <p class="aviso-error" role="alert">{{ error() }}</p>
    }
  `,
  styles: `
    :host { display: grid; gap: .6rem; }
    .numeros { display: grid; grid-template-columns: repeat(auto-fit, minmax(9.5rem, 1fr)); gap: .75rem; }
    .numeros > * { display: grid; align-content: start; gap: .1rem; min-width: 0; padding: .8rem 1rem; background: var(--panel); border: 1px solid var(--linea); border-radius: var(--radio); color: var(--tinta-suave); font-size: .85rem; text-decoration: none; }
    .numeros > a:hover { border-color: var(--primario); }
    strong { color: var(--tinta); font: 700 clamp(1.1rem, 5vw, 1.5rem)/1.25 var(--titulos); overflow-wrap: anywhere; }
    .numeros > .medio { background: var(--caja); }
  `,
})
export class ControlDelDia {
  protected readonly control = signal<ControlDia | null>(null);
  protected readonly error = signal('');

  constructor() {
    inject(HttpClient)
      .get<ControlDia>('/api/control-dia')
      .subscribe({ next: (c) => this.control.set(c), error: (e) => this.error.set(mensajeError(e)) });
  }
}
