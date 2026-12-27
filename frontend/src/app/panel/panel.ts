import { CurrencyPipe, DatePipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Component, computed, effect, inject, signal, untracked } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { auditTime, merge, Subscription } from 'rxjs';

import { mensajeError } from '../core/errores';
import { hoy } from '../core/fechas';
import { Actividad, Panel, Vendedor } from '../core/modelos';
import { TiempoReal } from '../core/tiempo-real';

/** Se actualiza solo con cada venta, cobro, movimiento de stock o alerta. */
@Component({
  selector: 'app-panel',
  imports: [CurrencyPipe, DatePipe, FormsModule, RouterLink],
  template: `
    <h1>Panel</h1>
    <div class="filtros">
      <label class="campo">Día <input type="date" [ngModel]="fecha()" (ngModelChange)="elegirDia($event)" /></label>
      <label class="campo">
        Vendedor
        <select [(ngModel)]="vendedor">
          <option value="">Todos</option>
          @for (v of vendedores(); track v.id) {
            <option [value]="v.id">{{ v.nombre }}</option>
          }
        </select>
      </label>
    </div>
    @if (error()) {
      <p class="aviso-error" role="alert">{{ error() }}</p>
    }
    @if (panel(); as p) {
      <dl class="totales">
        <div>
          <dt>Vendido</dt>
          <dd>{{ p.vendido | currency: 'ARS' : 'symbol-narrow' }}</dd>
          <span class="suave">{{ p.cantidadVentas }} {{ p.cantidadVentas === 1 ? 'venta' : 'ventas' }}</span>
        </div>
        <div>
          <dt>Cobrado</dt>
          <dd>{{ p.cobrado | currency: 'ARS' : 'symbol-narrow' }}</dd>
          <a routerLink="/cobros">Ver cobros</a>
        </div>
        <div>
          <dt>Deuda total, ahora</dt>
          <dd>{{ p.deudaTotal | currency: 'ARS' : 'symbol-narrow' }}</dd>
          <a routerLink="/deudores">Ver deudores</a>
        </div>
        <div>
          <dt>Alertas pendientes</dt>
          <dd [class.debe]="p.alertasPendientes">{{ p.alertasPendientes }}</dd>
          <a routerLink="/alertas">Ver alertas</a>
        </div>
      </dl>

      <section>
        <h2>Últimas ventas</h2>
        <ul class="lista enlaces">
          @for (v of p.ultimasVentas; track v.id) {
            <li [class.nueva]="nuevas().has(v.id)">
              <a [routerLink]="['/ventas', v.id]">
                <span class="datos">
                  <strong>{{ v.cliente }}</strong>
                  <span class="suave">{{ v.fecha | date: 'HH:mm' }}, {{ v.vendedor }}</span>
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
          } @empty {
            <li class="fila suave">No hay ventas este día.</li>
          }
        </ul>
        @if (p.cantidadVentas > p.ultimasVentas.length) {
          <a class="mas" routerLink="/ventas">Ver todas las ventas</a>
        }
      </section>

      <section>
        <h2>Vendedores</h2>
        <ul class="lista">
          @for (a of p.vendedores; track a.vendedorId) {
            <li class="fila">
              <span class="datos">
                <strong>{{ a.vendedor }}</strong>
                @if (a.visita) {
                  <span>
                    {{ a.visita | date: 'HH:mm' }}, <a [routerLink]="['/clientes', a.clienteId]">{{ a.cliente }}</a>
                  </span>
                  <span class="suave">
                    {{ a.direccion }}.
                    <a [href]="lugar(a)" target="_blank" rel="noopener">{{ a.latitud === null ? 'Buscar la dirección' : 'Ver dónde estaba' }}</a>
                  </span>
                } @else {
                  <span class="suave">Sin visitas este día</span>
                }
              </span>
              <span class="datos derecha">
                <span>Vendió {{ a.vendido | currency: 'ARS' : 'symbol-narrow' }}</span>
                <span>Cobró {{ a.cobrado | currency: 'ARS' : 'symbol-narrow' }}</span>
              </span>
            </li>
          } @empty {
            <li class="fila suave">Todavía no hay vendedores. Cargalos en <a routerLink="/usuarios">Usuarios</a>.</li>
          }
        </ul>
      </section>

      <section>
        <h2>Stock por vehículo, ahora</h2>
        <div class="vehiculos">
          @for (v of p.vehiculos; track v.id) {
            <details class="lista" [open]="p.vehiculos.length <= 3">
              <summary>
                <strong>{{ v.patente }}</strong> {{ v.vendedor ?? 'Sin vendedor' }}
                @if (enNegativo(v.items); as n) {
                  <span class="debe">{{ n }} en negativo</span>
                }
              </summary>
              <ul>
                @for (s of v.items; track s.productoId) {
                  <li><span>{{ s.producto }}</span><strong [class.debe]="s.cantidad < 0">{{ s.cantidad }}</strong></li>
                } @empty {
                  <li class="suave">Está vacío.</li>
                }
              </ul>
              <a [routerLink]="['/vehiculos', v.id]">Ver movimientos</a>
            </details>
          } @empty {
            <p class="suave">No hay vehículos activos para mostrar.</p>
          }
        </div>
      </section>
    } @else if (!error()) {
      <p class="suave">Cargando…</p>
    }
  `,
  styles: `
    :host { display: grid; gap: 1.5rem; }
    section { display: grid; gap: .6rem; }
    a:not(.enlaces a) { color: var(--primario); }
    .filtros { display: flex; flex-wrap: wrap; gap: .75rem; }
    .filtros .campo { flex: 1 1 9rem; max-width: 20rem; }
    .totales { display: grid; grid-template-columns: repeat(auto-fit, minmax(10rem, 1fr)); gap: .75rem; margin: 0; }
    .totales div { display: grid; align-content: start; padding: .9rem 1rem; background: var(--panel); border: 1px solid var(--linea); border-radius: var(--radio); }
    dt { color: var(--tinta-suave); }
    dd { margin: 0; font-size: clamp(1rem, 4.5vw, 1.35rem); font-weight: 700; overflow-wrap: anywhere; }
    .fila { display: flex; justify-content: space-between; align-items: center; gap: 1rem; padding: .8rem 1rem; }
    .mas { justify-self: start; }
    .lista { overflow: hidden; }
    .vehiculos { display: grid; grid-template-columns: repeat(auto-fill, minmax(min(100%, 17rem), 1fr)); align-items: start; gap: .75rem; }
    details { padding: 0 1rem .8rem; }
    details:not([open]) { padding-bottom: 0; }
    summary { min-height: 48px; padding: .7rem 0; cursor: pointer; }
    details ul { margin: 0 0 .5rem; padding: 0; list-style: none; }
    details li { display: flex; justify-content: space-between; gap: 1rem; padding: .25rem 0; overflow-wrap: anywhere; }
    @media (prefers-reduced-motion: no-preference) {
      .nueva { animation: llegar 4s ease-out; }
      @keyframes llegar { from { background: #fbdca4; } }
    }
  `,
})
export class PanelEnVivo {
  private readonly http = inject(HttpClient);
  protected readonly fecha = signal(hoy());
  protected readonly vendedor = signal('');
  protected readonly vendedores = signal<Vendedor[]>([]);
  protected readonly panel = signal<Panel | null>(null);
  protected readonly error = signal('');
  /** Ventas que llegaron con la pantalla abierta. */
  protected readonly nuevas = signal(new Set<number>());
  private readonly filtros = computed(() => ({
    fecha: this.fecha(),
    ...(this.vendedor() ? { vendedor: this.vendedor() } : {}),
  }));
  /** Si queda abierto de un día para el otro, pasa solo al día nuevo. */
  private siguiendoHoy = true;
  private pedido?: Subscription;

  constructor() {
    effect(() => {
      this.filtros();
      untracked(() => {
        this.panel.set(null);
        this.cargar();
      });
    });
    this.http.get<Vendedor[]>('/api/vendedores').subscribe({ next: (v) => this.vendedores.set(v), error: () => undefined });
    const vivo = inject(TiempoReal);
    merge(...['cuenta', 'stock', 'alertas'].map((canal) => vivo.escuchar(`/topic/admin/${canal}`)))
      .pipe(auditTime(300), takeUntilDestroyed())
      .subscribe(() => this.actualizar());
  }

  protected elegirDia(dia: string): void {
    if (!dia) return;
    this.siguiendoHoy = dia === hoy();
    this.fecha.set(dia);
  }

  protected lugar(a: Actividad): string {
    const donde = a.latitud === null ? a.direccion! : `${a.latitud},${a.longitud}`;
    return `https://www.google.com/maps/search/?api=1&query=${encodeURIComponent(donde)}`;
  }

  protected enNegativo(items: { cantidad: number }[]): number {
    return items.filter((i) => i.cantidad < 0).length;
  }

  private actualizar(): void {
    if (this.siguiendoHoy && this.fecha() !== hoy()) {
      this.fecha.set(hoy());
    } else {
      this.cargar();
    }
  }

  private cargar(): void {
    this.pedido?.unsubscribe();
    this.pedido = this.http.get<Panel>('/api/panel', { params: this.filtros() }).subscribe({
      next: (p) => {
        const previas = this.panel()?.ultimasVentas;
        if (previas) {
          const ultima = previas[0]?.id ?? 0;
          this.nuevas.set(new Set(p.ultimasVentas.filter((v) => v.id > ultima).map((v) => v.id)));
        } else {
          this.nuevas.set(new Set());
        }
        this.panel.set(p);
        this.error.set('');
      },
      error: (e) => this.error.set(mensajeError(e)),
    });
  }
}
