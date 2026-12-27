import { CurrencyPipe, DatePipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';

import { FiltroPeriodo } from '../compartido/filtro-periodo';
import { mensajeError } from '../core/errores';
import { Listado } from '../core/listado';
import { Pago } from '../core/modelos';
import { Sesion } from '../core/sesion';
import { MEDIOS } from './medio-pago';

@Component({
  selector: 'app-cobros',
  imports: [CurrencyPipe, DatePipe, RouterLink, FiltroPeriodo],
  template: `
    <h1>Cobros</h1>
    <app-filtro-periodo (cambio)="lista.filtrar($event)" />
    @if (error() || lista.error()) {
      <p class="aviso-error" role="alert">{{ error() || lista.error() }}</p>
    }
    @if (lista.items().length) {
      <ul class="lista">
        @for (p of lista.items(); track p.id) {
          <li>
            <span class="datos">
              <a [routerLink]="['/clientes', p.clienteId]"><strong>{{ p.cliente }}</strong></a>
              <span class="suave">{{ p.fecha | date: 'dd/MM/yyyy HH:mm' }}, {{ p.vendedor }}</span>
              @if (p.ventaId) {
                <a [routerLink]="['/ventas', p.ventaId]">Boleta {{ p.ventaId }}</a>
              }
              @if (p.medio) {
                <span class="suave">{{ medios[p.medio] }}</span>
              }
              @if (p.anuladoEn) {
                <span class="debe">Anulado: {{ p.motivoAnulacion }}</span>
              }
            </span>
            <span class="datos derecha">
              <strong [class.tachado]="p.anuladoEn">{{ p.importe | currency: 'ARS' : 'symbol-narrow' }}</strong>
              @if (sesion.esAdmin() && !p.ventaId && !p.anuladoEn) {
                <button type="button" class="boton secundario" (click)="anular(p)">Anular</button>
              }
            </span>
          </li>
        }
      </ul>
    } @else if (!lista.cargando() && !lista.error()) {
      <p class="suave">No hay cobros en este período.</p>
    }
    @if (lista.cargando()) {
      <p class="suave">Cargando…</p>
    } @else if (lista.hayMas()) {
      <button type="button" class="boton secundario" (click)="lista.verMas()">Ver más</button>
    }
  `,
  styles: `
    :host { display: grid; gap: 1.25rem; }
    li { display: flex; justify-content: space-between; align-items: center; gap: 1rem; padding: .8rem 1rem; }
    a { color: var(--primario); }
  `,
})
export class Cobros {
  private readonly http = inject(HttpClient);
  protected readonly sesion = inject(Sesion);
  protected readonly lista = new Listado<Pago>(this.http, () => '/api/pagos');
  protected readonly medios = MEDIOS;
  protected readonly error = signal('');

  protected anular(p: Pago): void {
    const motivo = prompt(`El pago de ${p.cliente} vuelve a sumarse a su deuda. ¿Por qué lo anulás?`)?.trim();
    if (!motivo) return;
    this.http.post(`/api/pagos/${p.id}/anular`, { motivo }).subscribe({
      next: () => {
        this.error.set('');
        this.lista.filtrar();
      },
      error: (e) => this.error.set(mensajeError(e)),
    });
  }
}
