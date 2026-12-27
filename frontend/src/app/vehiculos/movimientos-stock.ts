import { DatePipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Component, effect, inject, input, untracked } from '@angular/core';
import { RouterLink } from '@angular/router';

import { Listado } from '../core/listado';
import { MovimientoStock, TipoMovimiento } from '../core/modelos';

const TIPOS: Record<TipoMovimiento, string> = {
  CARGA: 'Carga',
  DESCARGA: 'Descarga',
  VENTA: 'Venta',
  DEVOLUCION: 'Devolución',
  AJUSTE: 'Ajuste',
  ANULACION: 'Venta anulada',
};

/** Movimientos de un vehículo, del más nuevo al más viejo. Con un producto, solo los de ese producto. */
@Component({
  selector: 'app-movimientos-stock',
  imports: [DatePipe, RouterLink],
  template: `
    @if (lista.error()) {
      <p class="aviso-error" role="alert">{{ lista.error() }}</p>
    }
    <ul class="lista">
      @for (m of lista.items(); track m.id) {
        <li [class.marcado]="m.ventaId !== null && m.ventaId === ventaId()">
          <span class="datos">
            <span>{{ tipos[m.tipo] }}: {{ m.producto }}</span>
            <span class="suave">{{ m.fecha | date: 'dd/MM/yyyy HH:mm' }}, {{ m.usuario }}</span>
            @if (m.motivo) {
              <span class="suave">{{ m.motivo }}</span>
            }
            @if (m.ventaId) {
              <a [routerLink]="['/ventas', m.ventaId]">Boleta {{ m.ventaId }}</a>
            }
          </span>
          <span class="datos derecha">
            <strong>{{ m.cantidad > 0 ? '+' : '' }}{{ m.cantidad }}</strong>
            <span class="suave">Quedó en {{ m.stockResultante }}</span>
          </span>
        </li>
      } @empty {
        <li class="suave">{{ lista.cargando() ? 'Cargando…' : 'Todavía no hay movimientos.' }}</li>
      }
    </ul>
    @if (lista.hayMas()) {
      <button type="button" class="boton secundario" [disabled]="lista.cargando()" (click)="lista.verMas()">Ver más</button>
    }
  `,
  styles: `
    :host { display: grid; gap: .6rem; }
    li { display: flex; justify-content: space-between; align-items: center; gap: 1rem; padding: .75rem 1rem; }
    .marcado { background: var(--amarillo-suave); }
    a { color: var(--primario); }
    .boton { justify-self: start; }
  `,
})
export class MovimientosStock {
  readonly vehiculoId = input.required<number>();
  readonly productoId = input<number>();
  /** Venta a resaltar. */
  readonly ventaId = input<number>();

  protected readonly tipos = TIPOS;
  protected readonly lista = new Listado<MovimientoStock>(
    inject(HttpClient),
    () => `/api/vehiculos/${this.vehiculoId()}/movimientos`,
  );

  constructor() {
    effect(() => {
      this.vehiculoId();
      this.productoId();
      untracked(() => this.cargar());
    });
  }

  cargar(): void {
    const producto = this.productoId();
    this.lista.filtrar(producto ? { producto: `${producto}` } : {});
  }
}
