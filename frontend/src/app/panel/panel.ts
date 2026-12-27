import { DatePipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Component, computed, effect, inject, signal, untracked } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { auditTime, merge, Subscription } from 'rxjs';

import { Icono } from '../compartido/icono';
import { Pesos } from '../compartido/pesos';
import { mensajeError } from '../core/errores';
import { hoy } from '../core/fechas';
import { Actividad, Panel, StockProducto, Vendedor } from '../core/modelos';
import { TiempoReal } from '../core/tiempo-real';

const MESES = ['Ene', 'Feb', 'Mar', 'Abr', 'May', 'Jun', 'Jul', 'Ago', 'Sep', 'Oct', 'Nov', 'Dic'];
const POCO_STOCK = 5;
const PRODUCTOS_POR_VEHICULO = 6;

/** Se actualiza solo con cada venta, cobro, movimiento de stock, alerta o transferencia. */
@Component({
  selector: 'app-panel',
  imports: [DatePipe, FormsModule, Icono, Pesos, RouterLink],
  template: `
    <div class="cabecera">
      <div>
        <h1>Panel de control en vivo</h1>
        <p class="suave">Seguimiento instantáneo de ventas, stock en vehículos, cobros y alertas.</p>
      </div>
      <div class="filtros">
        <label class="filtro">
          <app-icono nombre="persona" /><span class="suave">Vendedor:</span>
          <select [(ngModel)]="vendedor">
            <option value="">Todos ({{ vendedores().length }} {{ vendedores().length === 1 ? 'activo' : 'activos' }})</option>
            @for (v of vendedores(); track v.id) {
              <option [value]="v.id">{{ v.nombre }}</option>
            }
          </select>
          <app-icono class="flecha" nombre="flecha" />
        </label>
        <label class="filtro">
          <app-icono nombre="calendario" /><span class="suave">Fecha:</span>
          <strong>{{ textoFecha() }}</strong>
          <input #dia type="date" [ngModel]="fecha()" (ngModelChange)="elegirDia($event)" (click)="abrirCalendario(dia)" />
          <app-icono class="flecha" nombre="flecha" />
        </label>
      </div>
    </div>
    @if (error()) {
      <p class="aviso-error" role="alert">{{ error() }}</p>
    }
    @if (panel(); as p) {
      <div class="totales">
        <a class="tarjeta" routerLink="/ventas">
          <span class="rotulo">{{ esHoy() ? 'Ventas de hoy' : 'Ventas del día' }}<app-icono class="rojizo" nombre="caja" /></span>
          <strong>{{ p.vendido | pesos }}</strong>
          <span class="bien">
            {{ p.cantidadVentas }} {{ p.cantidadVentas === 1 ? 'boleta emitida' : 'boletas emitidas' }}{{ esHoy() ? ' hoy' : '' }}
          </span>
        </a>
        <a class="tarjeta" routerLink="/cobros">
          <span class="rotulo">{{ esHoy() ? 'Cobrado hoy' : 'Cobrado en el día' }}<app-icono class="bien" nombre="billete" /></span>
          <strong>{{ p.cobrado | pesos }}</strong>
          <span>{{ p.vendido ? (p.cobrado / p.vendido * 100).toFixed(0) + '% cobrado sobre ventas' : 'Sin ventas en el día' }}</span>
          <span>Efectivo {{ p.control.efectivo | pesos }} · Electrónico {{ p.control.electronico | pesos }}{{ p.control.sinIndicar ? ' · Sin indicar ' + (p.control.sinIndicar | pesos) : '' }}</span>
        </a>
        <a class="tarjeta" routerLink="/deudores">
          <span class="rotulo">Deuda total clientes<app-icono class="azul" nombre="billetera" /></span>
          <strong>{{ p.deudaTotal | pesos }}</strong>
          <span>{{ p.clientesConDeuda }} {{ p.clientesConDeuda === 1 ? 'cliente' : 'clientes' }} con saldo pendiente</span>
        </a>
        <a class="tarjeta" [class.alarma]="p.alertasPendientes" routerLink="/alertas">
          <span class="rotulo">Alertas de stock<app-icono nombre="alerta" /></span>
          <strong>{{ p.alertasPendientes }}</strong>
          <span>Ventas fuera de stock sin resolver</span>
        </a>
      </div>

      <div class="columnas">
        <div>
          <section class="tarjeta">
            <div class="titulo"><h2>Vendedores en calle</h2><span class="suave">Último cliente visitado</span></div>
            @for (a of p.vendedores; track a.vendedorId) {
              <div class="caja">
                <div class="par">
                  <h3>{{ a.vendedor }}@if (a.vehiculo) { · {{ a.vehiculo }}}</h3>
                  @if (a.visita) {
                    <span class="mono suave">{{ a.visita | date: 'HH:mm' }} hs</span>
                  }
                </div>
                @if (a.visita) {
                  <p>
                    <a [routerLink]="['/clientes', a.clienteId]">{{ a.cliente }}</a> ·
                    <a [href]="lugar(a)" target="_blank" rel="noopener" [title]="a.latitud === null ? 'Buscar la dirección en el mapa' : 'Ver en el mapa dónde estaba'">{{ a.direccion }}</a>
                  </p>
                }
                <div class="par">
                  <span class="mono bien">{{ a.ventas }} {{ a.ventas === 1 ? 'venta' : 'ventas' }} · {{ a.vendido | pesos }}</span>
                  @if (a.alertas) {
                    <span class="pildora roja">{{ a.alertas }} {{ a.alertas === 1 ? 'alerta' : 'alertas' }}</span>
                  } @else if (a.visita) {
                    <span class="pildora verde">{{ esHoy() ? 'En ruta' : 'Con visitas' }}</span>
                  } @else {
                    <span class="pildora quieta">Sin visitas</span>
                  }
                </div>
              </div>
            } @empty {
              <p>Todavía no hay vendedores. Cargalos en <a class="enlace" routerLink="/usuarios">Vendedores</a>.</p>
            }
          </section>

          <section class="tarjeta">
            <div class="titulo">
              <h2>Ventas al instante</h2>
              <span [class.bien]="conectado()">{{ conectado() ? 'Tiempo real' : 'Sin conexión' }}</span>
            </div>
            <ul class="ventas">
              @for (v of p.ultimasVentas; track v.id) {
                <li [class.nueva]="nuevas().has(v.id)">
                  <a [routerLink]="['/ventas', v.id]">
                    <span class="datos">
                      <span class="boleta">Boleta #{{ v.id }} · {{ v.cliente }}</span>
                      @if (v.anuladaEn) {
                        <span class="mal">{{ v.vendedor }} · Anulada</span>
                      } @else if (v.fueraDeStock) {
                        <span class="mal">{{ v.vendedor }} · Fuera de stock</span>
                      } @else {
                        <span class="suave">{{ v.vendedor }} · Pagó {{ v.pagado | pesos }}</span>
                      }
                    </span>
                    <span class="mono" [class.tachado]="v.anuladaEn">{{ v.total | pesos }}</span>
                  </a>
                </li>
              } @empty {
                <li><p>No hay ventas este día.</p></li>
              }
            </ul>
            @if (p.cantidadVentas > p.ultimasVentas.length) {
              <a class="enlace" routerLink="/ventas">Ver todas las ventas</a>
            }
          </section>
        </div>

        <section class="tarjeta">
          <div class="titulo"><h2>Stock por vehículo</h2><a class="enlace" routerLink="/vehiculos">Ver todos</a></div>
          @for (v of p.vehiculos; track v.id) {
            <div class="caja vehiculo">
              <div class="par">
                <h3><a [routerLink]="['/vehiculos', v.id]">{{ v.descripcion ?? v.patente }} · {{ v.vendedor ?? 'Sin vendedor' }}</a></h3>
                <span class="pildora {{ estado(v.items).clase }}">{{ estado(v.items).texto }}</span>
              </div>
              @for (s of visibles(v.items); track s.productoId) {
                <p class="par">
                  {{ s.producto }}
                  <span class="mono" [class.mal]="s.cantidad < 0" [class.poco]="poco(s.cantidad)">{{ s.cantidad }} u.</span>
                </p>
              }
              @if (v.items.length - visibles(v.items).length; as faltan) {
                <a class="enlace" [routerLink]="['/vehiculos', v.id]">Ver {{ faltan }} más</a>
              }
            </div>
          } @empty {
            <p>No hay vehículos activos para mostrar.</p>
          }
        </section>

        <div>
          <section class="tarjeta">
            <div class="titulo">
              <h2>Alertas de stock pendientes</h2>
              @if (p.alertasPendientes) {
                <span class="pildora roja">{{ p.alertasPendientes }} sin resolver</span>
              }
            </div>
            @for (a of p.alertas; track a.id) {
              <div class="caja alerta">
                <div class="par">
                  <div>
                    <h3>{{ a.producto }} · {{ a.vehiculo }}</h3>
                    <p>{{ a.vendedor }} · {{ a.cliente }} · {{ a.fecha | date: formatoDe(a.fecha) }} hs</p>
                  </div>
                  <span class="pildora roja mono">{{ a.diferencia }} u.</span>
                </div>
                <p>Figuraban {{ a.stockPrevio }} u., vendió {{ a.cantidad }} u. {{ a.motivo ? 'Motivo: "' + a.motivo + '"' : 'Sin motivo ingresado.' }}</p>
                <div class="botones">
                  <a class="boton" [routerLink]="['/alertas', a.id]">Resolver ajuste</a>
                  <a class="boton secundario" [routerLink]="['/vehiculos', a.vehiculoId]">Movimientos</a>
                </div>
              </div>
            } @empty {
              <p>No hay alertas pendientes.</p>
            }
            @if (p.alertasPendientes > p.alertas.length) {
              <a class="enlace" routerLink="/alertas">Ver las {{ p.alertasPendientes }} alertas</a>
            }
          </section>

          <section class="tarjeta">
            <div class="titulo">
              <h2>Avisos de transferencia</h2>
              @if (p.transferencias.length) {
                <a class="pildora amarilla" routerLink="/transferencias">{{ p.transferencias.length === 1 ? 'Pendiente' : p.transferencias.length + ' pendientes' }}</a>
              }
            </div>
            @for (t of p.transferencias; track t.id) {
              <p>
                {{ t.de }} solicitó pasar a <strong>{{ t.cliente }}</strong>
                {{ (t.saldo ?? 0) > 0 ? '(deuda ' + (t.saldo! | pesos) + ')' : '' }} a {{ t.a }}.
              </p>
            } @empty {
              <p>No hay pases esperando respuesta.</p>
            }
          </section>
        </div>
      </div>
    } @else if (!error()) {
      <p class="suave">Cargando…</p>
    }
  `,
  styles: `
    :host { display: grid; gap: 1.5rem; font-size: .875rem; }
    .filtros { display: flex; flex-wrap: wrap; gap: .5rem; }
    .filtro { position: relative; display: flex; flex: 1 0 auto; align-items: center; gap: .5rem; min-height: 38px; padding: 0 .75rem; background: var(--panel); border: 1px solid var(--linea); border-radius: 8px; }
    .filtro:focus-within { outline: 3px solid #005c7a; outline-offset: 2px; }
    .filtro .suave { font-size: .8rem; }
    .filtro strong, select { font-weight: 600; }
    select { flex: 1; align-self: stretch; max-width: 14rem; margin-right: -2rem; padding: 0 2rem 0 0; border: 0; outline: 0; appearance: none; background: none; color: inherit; font: inherit; font-weight: 600; cursor: pointer; }
    .flecha { margin-left: auto; color: var(--tinta-suave); pointer-events: none; }
    input { position: absolute; inset: 0; width: 100%; opacity: 0; cursor: pointer; }
    @media (pointer: coarse) { .filtro { min-height: 48px; } }

    .tarjeta { display: grid; align-content: start; gap: .75rem; min-width: 0; padding: 1rem; background: var(--panel); border: 1px solid var(--linea); border-radius: 8px; color: inherit; text-decoration: none; }
    .totales { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 1rem; }
    .totales .tarjeta { gap: .25rem; color: var(--tinta-suave); font-size: .78rem; }
    a.tarjeta:hover { border-color: var(--primario); }
    .rotulo { display: flex; justify-content: space-between; gap: .5rem; font-weight: 600; letter-spacing: .05em; text-transform: uppercase; }
    .rotulo app-icono { font-size: 1rem; }
    .totales strong { color: var(--tinta); font: 700 clamp(1.35rem, 2.9vw, 2.3rem)/1.2 var(--titulos); overflow-wrap: anywhere; }
    .totales .alarma, .alarma strong { background: var(--peligro-suave); color: var(--peligro); }
    .rojizo { color: var(--primario); }
    .azul { color: #005c7a; }
    .bien, .totales .bien { color: var(--verde); }
    .mal { color: #ba1a1a; }
    .poco { color: var(--ambar); }

    .columnas { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); align-items: start; gap: 1.5rem; }
    .columnas > div { display: grid; gap: 1rem; min-width: 0; }
    .titulo, .par { display: flex; justify-content: space-between; align-items: center; gap: .75rem; }
    .titulo { font-size: .78rem; font-weight: 600; }
    h2 { font-size: 1rem; }
    h3 { margin: 0; font-size: .9rem; font-weight: 600; }
    .par > :first-child { min-width: 0; overflow-wrap: anywhere; }
    p { font-size: .78rem; color: var(--tinta-suave); overflow-wrap: anywhere; }
    .par .par, p.par { color: var(--tinta-suave); }
    .caja { display: grid; gap: .35rem; padding: .75rem; background: var(--caja); border-radius: 8px; }
    .caja a:not(.boton, .enlace) { color: inherit; text-decoration: none; }
    .caja a:not(.boton):hover { text-decoration: underline; }
    .vehiculo { gap: .15rem; background: none; border: 1px solid var(--linea); }
    .vehiculo .par:first-child { margin-bottom: .2rem; }
    .vehiculo .mono:not(.mal, .poco) { color: var(--tinta); }
    .alerta { gap: .5rem; border: 1px solid var(--linea); }
    .alerta .par { align-items: start; }
    .mono { flex: none; font-family: var(--mono); font-size: .78rem; font-weight: 400; }
    .quieta { background: #e7e2de; }
    .enlace { justify-self: start; color: var(--primario); font-size: .78rem; font-weight: 600; }
    .titulo .enlace, .titulo .pildora { text-decoration: none; }
    .botones { display: flex; flex-wrap: wrap; gap: .5rem; margin-top: .15rem; }
    .boton { justify-content: center; min-height: 36px; padding: 0 .8rem; font-size: .875rem; }
    .boton:first-child { flex: 1; }
    @media (pointer: coarse) { .boton { min-height: 48px; } }
    .ventas { margin: 0; padding: 0; list-style: none; }
    .ventas li + li { border-top: 1px solid #ece3df; }
    .ventas a { display: flex; justify-content: space-between; align-items: center; gap: .75rem; padding: .55rem 0; color: inherit; text-decoration: none; font-size: .78rem; }
    .ventas a:hover .boleta { text-decoration: underline; }
    .boleta, .ventas .mono { font-size: .875rem; }

    @media (max-width: 64rem) {
      .columnas { grid-template-columns: repeat(2, minmax(0, 1fr)); }
      .totales { grid-template-columns: repeat(2, minmax(0, 1fr)); }
    }
    @media (max-width: 44rem) {
      :host { gap: 1rem; }
      .columnas { grid-template-columns: minmax(0, 1fr); gap: 1rem; }
      .totales { gap: .75rem; }
      .totales .tarjeta { padding: .75rem; }
      .filtros { flex: 1 0 100%; }
    }
    @media (prefers-reduced-motion: no-preference) {
      .nueva { animation: llegar 4s ease-out; }
      @keyframes llegar { from { background: var(--verde-suave); } }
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
  protected readonly esHoy = computed(() => this.fecha() === hoy());
  protected readonly textoFecha = computed(() => {
    const [anio, mes, dia] = this.fecha().split('-').map(Number);
    return `${this.esHoy() ? 'Hoy, ' : ''}${dia} ${MESES[mes - 1]}${this.esHoy() ? '' : ` ${anio}`}`;
  });
  private readonly vivo = inject(TiempoReal);
  protected readonly conectado = this.vivo.conectado;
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
    merge(...['cuenta', 'stock', 'alertas', 'transferencias'].map((canal) => this.vivo.escuchar(`/topic/admin/${canal}`)))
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

  protected abrirCalendario(campo: HTMLInputElement): void {
    try {
      campo.showPicker();
    } catch {
      // Sin showPicker queda el comportamiento del navegador
    }
  }

  /** Las alertas quedan hasta resolverlas: si no son de hoy, muestran también el día. */
  protected formatoDe(fecha: string): string {
    return new Date(fecha).toDateString() === new Date().toDateString() ? 'HH:mm' : 'dd/MM HH:mm';
  }

  protected estado(items: StockProducto[]): { texto: string; clase: string } {
    if (items.some((i) => i.cantidad < 0)) return { texto: 'Negativo', clase: 'roja' };
    return items.length ? { texto: 'Stock OK', clase: 'verde' } : { texto: 'Vacío', clase: '' };
  }

  protected poco(cantidad: number): boolean {
    return cantidad >= 0 && cantidad <= POCO_STOCK;
  }

  /** Si no entran todos, primero lo que falta o está por faltar. */
  protected visibles(items: StockProducto[]): StockProducto[] {
    return items.length <= PRODUCTOS_POR_VEHICULO
      ? items
      : [...items].sort((a, b) => a.cantidad - b.cantidad).slice(0, PRODUCTOS_POR_VEHICULO);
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
