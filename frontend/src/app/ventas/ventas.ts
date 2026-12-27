import { CurrencyPipe, DatePipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Component, inject } from '@angular/core';
import { RouterLink } from '@angular/router';

import { FiltroPeriodo } from '../compartido/filtro-periodo';
import { Listado } from '../core/listado';
import { VentaResumen } from '../core/modelos';

@Component({
  selector: 'app-ventas',
  imports: [CurrencyPipe, DatePipe, RouterLink, FiltroPeriodo],
  template: `
    <h1>Ventas</h1>
    <app-filtro-periodo (cambio)="lista.filtrar($event)" />
    @if (lista.error()) {
      <p class="aviso-error" role="alert">{{ lista.error() }}</p>
    }
    @if (lista.items().length) {
      <ul class="lista enlaces">
        @for (v of lista.items(); track v.id) {
          <li>
            <a [routerLink]="['/ventas', v.id]">
              <span class="datos">
                <strong>{{ v.cliente }}</strong>
                <span class="suave">Boleta {{ v.id }}, {{ v.fecha | date: 'dd/MM/yyyy HH:mm' }}</span>
                <span class="suave">{{ v.vendedor }}</span>
                @if (v.anuladaEn) {
                  <span class="debe">Anulada</span>
                } @else if (v.fueraDeStock) {
                  <span class="debe">Fuera de stock</span>
                }
              </span>
              <span class="datos derecha">
                <strong [class.tachado]="v.anuladaEn">{{ v.total | currency: 'ARS' : 'symbol-narrow' }}</strong>
                <span class="suave">Pagó {{ v.pagado | currency: 'ARS' : 'symbol-narrow' }}</span>
              </span>
            </a>
          </li>
        }
      </ul>
    } @else if (!lista.cargando() && !lista.error()) {
      <p class="suave">No hay ventas en este período.</p>
    }
    @if (lista.cargando()) {
      <p class="suave">Cargando…</p>
    } @else if (lista.hayMas()) {
      <button type="button" class="boton secundario" (click)="lista.verMas()">Ver más</button>
    }
  `,
  styles: `:host { display: grid; gap: 1.25rem; }`,
})
export class Ventas {
  protected readonly lista = new Listado<VentaResumen>(inject(HttpClient), () => '/api/ventas');
}
