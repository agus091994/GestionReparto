import { HttpClient } from '@angular/common/http';
import { Component, effect, inject, input, linkedSignal, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';

import { hoy } from '../core/fechas';
import { Filtros } from '../core/listado';
import { Vendedor } from '../core/modelos';
import { Sesion } from '../core/sesion';

/** Período (hoy, si no se indica otro inicio) y vendedor, este último solo para el admin. */
@Component({
  selector: 'app-filtro-periodo',
  imports: [FormsModule],
  template: `
    <label class="campo">Desde <input type="date" [(ngModel)]="desde" /></label>
    <label class="campo">Hasta <input type="date" [(ngModel)]="hasta" /></label>
    @if (sesion.esAdmin()) {
      <label class="campo">
        Vendedor
        <select [(ngModel)]="vendedor">
          <option value="">Todos</option>
          @for (v of vendedores(); track v.id) {
            <option [value]="v.id">{{ v.nombre }}</option>
          }
        </select>
      </label>
    }
  `,
  styles: `
    :host { display: flex; flex-wrap: wrap; gap: .75rem; }
    .campo { flex: 1 1 8.5rem; }
  `,
})
export class FiltroPeriodo {
  readonly inicio = input(hoy());
  readonly cambio = output<Filtros>();

  protected readonly sesion = inject(Sesion);
  protected readonly desde = linkedSignal(() => this.inicio());
  protected readonly hasta = signal(hoy());
  protected readonly vendedor = signal('');
  protected readonly vendedores = signal<Vendedor[]>([]);

  constructor() {
    effect(() => {
      const filtros = { desde: this.desde(), hasta: this.hasta(), vendedor: this.vendedor() };
      this.cambio.emit(Object.fromEntries(Object.entries(filtros).filter(([, valor]) => valor)));
    });
    if (this.sesion.esAdmin()) {
      inject(HttpClient).get<Vendedor[]>('/api/vendedores').subscribe({ next: (v) => this.vendedores.set(v), error: () => undefined });
    }
  }
}
