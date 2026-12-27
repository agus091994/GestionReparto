import { CurrencyPipe, DatePipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Component, computed, effect, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Subscription } from 'rxjs';

import { mensajeError } from '../core/errores';
import { hoy } from '../core/fechas';
import { Parada, Ruta, Vendedor } from '../core/modelos';
import { Sesion } from '../core/sesion';
import { ubicacionActual } from '../core/ubicacion';
import { comoLlegar, tramos } from './google-maps';
import { MapaRuta, PuntoRuta } from './mapa-ruta';

/** El vendedor arma la suya; el admin mira la de cualquiera. Cada cambio se guarda en el momento. */
@Component({
  selector: 'app-ruta',
  imports: [CurrencyPipe, DatePipe, FormsModule, RouterLink, MapaRuta],
  template: `
    <h1>{{ sesion.esAdmin() ? 'Rutas' : 'Mi ruta' }}</h1>
    <div class="filtros">
      <label class="campo">
        Día
        <input type="date" [min]="sesion.esAdmin() ? '' : hoy" [(ngModel)]="fecha" />
      </label>
      @if (sesion.esAdmin()) {
        <label class="campo">
          Vendedor
          <select [(ngModel)]="vendedor">
            <option value="">Elegí un vendedor</option>
            @for (v of vendedores(); track v.id) {
              <option [value]="v.id">{{ v.nombre }}</option>
            }
          </select>
        </label>
      }
    </div>
    @if (error()) {
      <p class="aviso-error" role="alert">
        {{ error() }} <button type="button" class="boton secundario" (click)="cargar()">Actualizar</button>
      </p>
    }
    @if (ruta(); as r) {
      @if (r.paradas.length) {
        @if (puntos().length) {
          <app-mapa-ruta [puntos]="puntos()" />
        }
        @if (sinUbicacion(); as n) {
          <p class="aviso">
            {{ n === 1 ? 'Una parada no tiene la ubicación marcada: no aparece' : n + ' paradas no tienen la ubicación marcada: no aparecen' }}
            en el mapa ni en el recorrido de Google Maps. Se marca editando el cliente.
          </p>
        }
        <div class="acciones">
          @if (editable() && pendientes().length > 1) {
            <button type="button" class="boton" [disabled]="ocupado()" (click)="ordenar()">
              {{ ordenando() ? 'Ordenando…' : 'Ordenar por cercanía' }}
            </button>
          }
          @for (url of enlaces(); track url) {
            <a class="boton secundario" [href]="url" target="_blank" rel="noopener">
              Abrir en Google Maps{{ enlaces().length > 1 ? ' (tramo ' + ($index + 1) + ')' : '' }}
            </a>
          }
        </div>
        @if (avisoOrden()) {
          <p class="suave" role="status">{{ avisoOrden() }}</p>
        }
      }

      <section>
        <h2>Paradas{{ r.paradas.length ? ' (' + hechas() + ' de ' + r.paradas.length + ' entregadas)' : '' }}</h2>
        <ol class="lista">
          @for (p of r.paradas; track p.pedidoId; let i = $index) {
            <li [class.lista-hecha]="p.estado === 'ENTREGADO'">
              <span class="numero-parada" [class.hecha]="p.estado === 'ENTREGADO'">{{ i + 1 }}</span>
              <span class="datos">
                <a [routerLink]="['/clientes', p.clienteId]"><strong>{{ p.cliente }}</strong></a>
                <span>{{ p.direccion }}</span>
                @if (p.notas) {
                  <span class="suave">{{ p.notas }}</span>
                }
                <span class="suave">
                  <a [routerLink]="['/pedidos', p.pedidoId]">Pedido {{ p.pedidoId }}</a>, {{ p.total | currency: 'ARS' : 'symbol-narrow' }}
                </span>
                @if (p.ventaId) {
                  <span class="a-favor">Entregado. <a [routerLink]="['/ventas', p.ventaId]">Ver boleta {{ p.ventaId }}</a></span>
                }
              </span>
              @if (p.estado === 'PENDIENTE' && editable()) {
                <span class="flechas">
                  <button type="button" class="boton secundario" [attr.aria-label]="'Subir a ' + p.cliente" [disabled]="ocupado() || i === hechas()" (click)="mover(i, -1)">↑</button>
                  <button type="button" class="boton secundario" [attr.aria-label]="'Bajar a ' + p.cliente" [disabled]="ocupado() || i === r.paradas.length - 1" (click)="mover(i, 1)">↓</button>
                </span>
              }
              @if (p.estado === 'PENDIENTE') {
                <div class="acciones">
                  @if (!sesion.esAdmin()) {
                    <a class="boton" routerLink="/ventas/nueva" [queryParams]="{ pedido: p.pedidoId }">Entregar</a>
                  }
                  <a class="boton secundario" [href]="comoLlegar(p)" target="_blank" rel="noopener">Cómo llegar</a>
                  @if (editable()) {
                    <button type="button" class="boton secundario" [attr.aria-label]="'Quitar a ' + p.cliente" [disabled]="ocupado()" (click)="quitar(p)">Quitar</button>
                  }
                </div>
              }
            </li>
          } @empty {
            <li class="suave">
              {{ !editable() ? 'No hay ruta armada para este día.' : r.disponibles.length ? 'Agregá pedidos de la lista de abajo.' : 'No hay pedidos para entregar este día.' }}
            </li>
          }
        </ol>
      </section>

      @if (r.disponibles.length) {
        <section>
          <div class="cabecera">
            <h2>Pedidos sin agregar</h2>
            @if (editable() && r.disponibles.length > 1) {
              <button type="button" class="boton secundario" [disabled]="ocupado()" (click)="agregar(r.disponibles)">Agregar todos</button>
            }
          </div>
          <ul class="lista">
            @for (p of r.disponibles; track p.pedidoId) {
              <li>
                <span class="datos">
                  <strong>{{ p.cliente }}</strong>
                  <span>{{ p.direccion }}</span>
                  <span [class]="p.fechaEntrega < r.fecha ? 'debe' : 'suave'">
                    {{ p.fechaEntrega < r.fecha ? 'Atrasado, era para el' : 'Para el' }} {{ p.fechaEntrega | date: 'dd/MM/yyyy' }}
                  </span>
                </span>
                @if (editable()) {
                  <button type="button" class="boton secundario" [attr.aria-label]="'Agregar a ' + p.cliente" [disabled]="ocupado()" (click)="agregar([p])">Agregar</button>
                }
              </li>
            }
          </ul>
        </section>
      }
    } @else if (!error()) {
      <p class="suave">{{ sesion.esAdmin() && !vendedor() ? 'Elegí un vendedor para ver su ruta.' : 'Cargando…' }}</p>
    }
  `,
  styles: `
    :host, section { display: grid; gap: 1.25rem; }
    section { gap: .6rem; }
    .lista { overflow: hidden; }
    .filtros { display: flex; flex-wrap: wrap; gap: .75rem; }
    .filtros .campo { flex: 1 1 9rem; max-width: 20rem; }
    li { display: flex; flex-wrap: wrap; align-items: center; gap: .6rem .75rem; padding: .8rem 1rem; }
    li .datos { flex: 1; }
    li .acciones { flex: 1 0 100%; }
    .flechas { display: flex; flex: none; gap: .4rem; }
    .flechas .boton { padding: 0 .9rem; }
    .numero-parada { flex: none; align-self: start; width: 30px; height: 30px; }
    .lista-hecha { background: var(--fondo); }
    a:not(.boton) { color: var(--primario); }
  `,
})
export class RutaDelDia {
  private readonly http = inject(HttpClient);
  protected readonly sesion = inject(Sesion);
  protected readonly hoy = hoy();
  protected readonly comoLlegar = comoLlegar;
  protected readonly fecha = signal(this.hoy);
  protected readonly vendedor = signal('');
  protected readonly vendedores = signal<Vendedor[]>([]);
  protected readonly ruta = signal<Ruta | null>(null);
  protected readonly guardando = signal(false);
  protected readonly ordenando = signal(false);
  protected readonly error = signal('');
  protected readonly avisoOrden = signal('');
  private pedido?: Subscription;

  protected readonly ocupado = computed(() => this.guardando() || this.ordenando());
  protected readonly editable = computed(() => !this.sesion.esAdmin() && (this.ruta()?.fecha ?? '') >= this.hoy);
  protected readonly pendientes = computed(() => this.ruta()?.paradas.filter((p) => p.estado === 'PENDIENTE') ?? []);
  protected readonly hechas = computed(() => (this.ruta()?.paradas.length ?? 0) - this.pendientes().length);
  protected readonly sinUbicacion = computed(() => this.pendientes().filter((p) => p.latitud === null).length);
  protected readonly enlaces = computed(() => tramos(this.pendientes()));
  protected readonly puntos = computed(() => {
    const puntos: (PuntoRuta & { primera: number; ultima: number })[] = [];
    this.ruta()?.paradas.forEach((p, i) => {
      if (p.latitud === null || p.longitud === null) return;
      const hecha = p.estado === 'ENTREGADO';
      const previo = puntos.at(-1);
      if (previo?.ultima === i && previo.lat === p.latitud && previo.lng === p.longitud && previo.hecha === hecha) {
        previo.ultima = i + 1;
        previo.numero = `${previo.primera}-${i + 1}`;
        return;
      }
      puntos.push({ numero: `${i + 1}`, nombre: p.cliente, lat: p.latitud, lng: p.longitud, hecha, primera: i + 1, ultima: i + 1 });
    });
    return puntos;
  });

  constructor() {
    effect(() => {
      this.fecha();
      this.vendedor();
      this.cargar();
    });
    if (this.sesion.esAdmin()) {
      this.http.get<Vendedor[]>('/api/vendedores').subscribe({
        next: (v) => this.vendedores.set(v),
        error: (e) => this.error.set(mensajeError(e)),
      });
    }
  }

  protected cargar(): void {
    this.pedido?.unsubscribe();
    this.guardando.set(false);
    this.error.set('');
    this.avisoOrden.set('');
    this.ruta.set(null);
    if (!this.fecha() || (this.sesion.esAdmin() && !this.vendedor())) return;
    const params = { fecha: this.fecha(), ...(this.vendedor() ? { vendedor: this.vendedor() } : {}) };
    this.pedido = this.http.get<Ruta>('/api/rutas', { params }).subscribe({
      next: (r) => this.ruta.set(r),
      error: (e) => this.error.set(mensajeError(e)),
    });
  }

  protected agregar(nuevos: Parada[]): void {
    this.guardar([...this.pendientes(), ...nuevos]);
  }

  protected quitar(p: Parada): void {
    this.guardar(this.pendientes().filter((x) => x !== p));
  }

  protected mover(indice: number, paso: number): void {
    const lista = [...this.pendientes()];
    const i = indice - this.hechas();
    [lista[i], lista[i + paso]] = [lista[i + paso], lista[i]];
    this.guardar(lista);
  }

  protected async ordenar(): Promise<void> {
    const fecha = this.fecha();
    this.ordenando.set(true);
    const desde = await ubicacionActual();
    this.ordenando.set(false);
    // Mientras se buscaba la ubicación pudo cambiar de día
    if (fecha !== this.fecha() || !this.ruta()) return;
    this.guardar(this.pendientes(), { ordenar: true, ...desde });
    this.avisoOrden.set(
      desde.latitud === null
        ? 'No se pudo usar tu ubicación: el recorrido empieza por la punta más conveniente.'
        : 'Ordenado desde donde estás, en línea recta.',
    );
  }

  private guardar(paradas: Parada[], orden: object = { ordenar: false }): void {
    if (this.guardando()) return;
    this.guardando.set(true);
    this.error.set('');
    this.avisoOrden.set('');
    this.pedido = this.http
      .put<Ruta>('/api/rutas', { fecha: this.fecha(), pedidoIds: paradas.map((p) => p.pedidoId), ...orden })
      .subscribe({
        next: (r) => {
          this.ruta.set(r);
          this.guardando.set(false);
        },
        error: (e) => {
          this.guardando.set(false);
          this.avisoOrden.set('');
          this.error.set(mensajeError(e));
        },
      });
  }
}
