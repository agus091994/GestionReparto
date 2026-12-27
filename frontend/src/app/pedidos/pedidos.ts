import { CurrencyPipe, DatePipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Component, computed, effect, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';

import { hoy } from '../core/fechas';
import { Listado } from '../core/listado';
import { PedidoResumen, Vendedor } from '../core/modelos';
import { Sesion } from '../core/sesion';

@Component({
  selector: 'app-pedidos',
  imports: [CurrencyPipe, DatePipe, FormsModule, RouterLink],
  template: `
    <div class="cabecera">
      <h1>Pedidos</h1>
      <a class="boton" routerLink="/clientes">Elegir cliente para un pedido</a>
    </div>
    <div class="filtros">
      <label class="campo">
        Estado
        <select [(ngModel)]="estado">
          <option value="PENDIENTE">Pendientes</option>
          <option value="ENTREGADO">Entregados</option>
          <option value="CANCELADO">Cancelados</option>
          <option value="">Todos</option>
        </select>
      </label>
      <label class="campo">
        Día de entrega
        <input type="date" [(ngModel)]="dia" />
      </label>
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
    </div>
    @if (lista.error()) {
      <p class="aviso-error" role="alert">{{ lista.error() }}</p>
    }
    @if (lista.items().length) {
      <ul class="lista enlaces">
        @for (p of lista.items(); track p.id) {
          <li>
            <a [routerLink]="['/pedidos', p.id]">
              <span class="datos">
                <strong>{{ p.cliente }}</strong>
                <span class="suave">{{ p.direccion }}</span>
                <span class="suave">Pedido {{ p.id }}, lo tomó {{ p.creadoPor }}</span>
              </span>
              <span class="datos derecha">
                <strong>{{ p.total | currency: 'ARS' : 'symbol-narrow' }}</strong>
                <span [class]="p.estado === 'PENDIENTE' && p.fechaEntrega < hoy ? 'debe' : 'suave'">
                  {{ p.fechaEntrega | date: 'dd/MM/yyyy' }}
                </span>
                @if (!estado()) {
                  <span class="suave">{{ nombres[p.estado] }}</span>
                }
              </span>
            </a>
          </li>
        }
      </ul>
    } @else if (!lista.cargando() && !lista.error()) {
      <p class="suave">No hay pedidos con estos filtros.</p>
    }
    @if (lista.cargando()) {
      <p class="suave">Cargando…</p>
    } @else if (lista.hayMas()) {
      <button type="button" class="boton secundario" (click)="lista.verMas()">Ver más</button>
    }
  `,
  styles: `
    :host { display: grid; gap: 1.25rem; }
    .filtros { display: flex; flex-wrap: wrap; gap: .75rem; }
    .campo { flex: 1 1 9rem; }
  `,
})
export class Pedidos {
  private readonly http = inject(HttpClient);
  protected readonly sesion = inject(Sesion);
  protected readonly lista = new Listado<PedidoResumen>(this.http, () => '/api/pedidos');
  protected readonly hoy = hoy();
  protected readonly nombres = { PENDIENTE: 'Pendiente', ENTREGADO: 'Entregado', CANCELADO: 'Cancelado' };
  protected readonly estado = signal('PENDIENTE');
  protected readonly dia = signal('');
  protected readonly vendedor = signal('');
  protected readonly vendedores = signal<Vendedor[]>([]);
  private readonly filtros = computed(() =>
    Object.fromEntries(
      Object.entries({ estado: this.estado(), desde: this.dia(), hasta: this.dia(), vendedor: this.vendedor() })
        .filter(([, valor]) => valor),
    ),
  );

  constructor() {
    effect(() => this.lista.filtrar(this.filtros()));
    if (this.sesion.esAdmin()) {
      this.http.get<Vendedor[]>('/api/vendedores').subscribe({ next: (v) => this.vendedores.set(v), error: () => undefined });
    }
  }
}
