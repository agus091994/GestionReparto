import { HttpClient } from '@angular/common/http';
import { Component, computed, inject, input, OnInit, signal, viewChild } from '@angular/core';
import { Router, RouterLink } from '@angular/router';

import { MapaPunto } from '../compartido/mapa-punto';
import { Saldo } from '../compartido/saldo';
import { mensajeError } from '../core/errores';
import { Cliente, DiasCliente, Pagina, Transferencia } from '../core/modelos';
import { Sesion } from '../core/sesion';
import { HistorialCliente } from '../cuenta/historial-cliente';
import { PagoDialogo } from '../cuenta/pago-dialogo';
import { DiasVisita } from '../ruta/dias-visita';
import { TransferirDialogo } from '../transferencias/transferir-dialogo';

@Component({
  selector: 'app-cliente-ficha',
  imports: [RouterLink, Saldo, MapaPunto, DiasVisita, HistorialCliente, PagoDialogo, TransferirDialogo],
  template: `
    @if (error()) {
      <p class="aviso-error" role="alert">{{ error() }}</p>
    }
    @if (cliente(); as c) {
      <div class="cabecera">
        <h1>{{ c.nombre }}</h1>
        <div class="acciones">
          @if (c.activo) {
            @if (!sesion.esAdmin()) {
              <a class="boton" routerLink="/ventas/nueva" [queryParams]="{ cliente: c.id }">Nueva venta</a>
            }
            <a class="boton secundario" routerLink="/pedidos/nuevo" [queryParams]="{ cliente: c.id }">Nuevo pedido</a>
            <button type="button" class="boton secundario" (click)="pago().abrir()">Registrar pago</button>
            <a class="boton secundario" [routerLink]="['/clientes', c.id, 'editar']">Editar</a>
            @if (!pendiente()) {
              <button type="button" class="boton secundario" (click)="transferir().abrir([c])">Transferir</button>
            }
            <button type="button" class="boton secundario" (click)="darDeBaja(c)">Dar de baja</button>
          } @else {
            <button type="button" class="boton" (click)="reactivar(c)">Reactivar</button>
          }
        </div>
      </div>
      @if (!c.activo) {
        <p class="suave">Este cliente está dado de baja.</p>
      }
      @if (pendiente(); as t) {
        <p class="aviso">
          {{ t.a }} todavía no aceptó este cliente. <a routerLink="/transferencias">Ver transferencias</a>
        </p>
      }
      <p class="saldo"><app-saldo [valor]="c.saldo" /></p>
      <dl>
        <dt>Teléfono</dt>
        <dd><a [href]="'https://wa.me/' + c.telefono" target="_blank" rel="noopener">+{{ c.telefono }} (WhatsApp)</a></dd>
        <dt>Dirección</dt>
        <dd>{{ c.direccion }}</dd>
        @if (sesion.esAdmin()) {
          <dt>Vendedor</dt>
          <dd>
            {{ c.vendedor }}
            @if (transferencias().length) {
              (<a routerLink="/transferencias" [queryParams]="{ cliente: c.id }">ver transferencias</a>)
            }
          </dd>
        }
        @if (c.notas) {
          <dt>Notas</dt>
          <dd class="notas">{{ c.notas }}</dd>
        }
      </dl>
      @if (dias(); as d) {
        @if (c.activo) {
          <section class="visitas">
            <h2>Días de visita</h2>
            <app-dias-visita [dato]="d" (cambiado)="dias.set($event)" />
          </section>
        }
      }
      @if (punto(); as p) {
        <app-mapa-punto [punto]="p" />
        <a [href]="'https://www.google.com/maps/search/?api=1&query=' + p.lat + ',' + p.lng" target="_blank" rel="noopener">
          Abrir en Google Maps
        </a>
      }
      <app-historial-cliente [clienteId]="c.id" />
      <app-pago-dialogo [cliente]="c" (registrado)="alPagar()" />
      <app-transferir-dialogo (transferido)="cargar()" />
    } @else if (!error()) {
      <p class="suave">Cargando…</p>
    }
  `,
  styles: `
    :host { display: grid; gap: 1.25rem; }
    .visitas { display: grid; gap: .6rem; }
    .saldo { font-size: 1.35rem; }
    dl { display: grid; gap: .15rem; margin: 0; }
    dt { color: var(--tinta-suave); }
    dd { margin: 0 0 .75rem; overflow-wrap: anywhere; }
    .notas { white-space: pre-line; }
    a:not(.boton) { color: var(--primario); }
  `,
})
export class ClienteFicha implements OnInit {
  readonly id = input.required<string>();

  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);
  protected readonly sesion = inject(Sesion);
  protected readonly pago = viewChild.required(PagoDialogo);
  protected readonly transferir = viewChild.required(TransferirDialogo);
  private readonly historial = viewChild(HistorialCliente);
  protected readonly cliente = signal<Cliente | null>(null);
  protected readonly transferencias = signal<Transferencia[]>([]);
  protected readonly dias = signal<DiasCliente | null>(null);
  protected readonly pendiente = computed(() => this.transferencias().find((t) => t.estado === 'PENDIENTE'));
  protected readonly error = signal('');
  protected readonly punto = computed(() => {
    const c = this.cliente();
    return c?.latitud != null && c.longitud != null ? { lat: c.latitud, lng: c.longitud } : null;
  });

  ngOnInit(): void {
    this.cargar();
  }

  protected alPagar(): void {
    this.cargar();
    this.historial()?.recargar();
  }

  protected cargar(): void {
    this.http.get<Pagina<Transferencia>>('/api/transferencias', { params: { cliente: this.id() } }).subscribe({
      next: (r) => this.transferencias.set(r.items),
      error: () => undefined,
    });
    this.http.get<DiasCliente[]>('/api/rutas/dias', { params: { cliente: this.id() } }).subscribe({
      next: ([d]) => this.dias.set(d ?? null),
      error: () => undefined,
    });
    this.http.get<Cliente>(`/api/clientes/${this.id()}`).subscribe({
      next: (c) => this.cliente.set(c),
      error: (e) => this.error.set(mensajeError(e)),
    });
  }

  protected darDeBaja(c: Cliente): void {
    if (!confirm(`¿Dar de baja a ${c.nombre}? Su historial se conserva y solo el administrador puede reactivarlo.`)) return;
    this.http.delete(`/api/clientes/${c.id}`).subscribe({
      next: () => this.router.navigateByUrl('/clientes'),
      error: (e) => this.error.set(mensajeError(e)),
    });
  }

  protected reactivar(c: Cliente): void {
    this.http.post<Cliente>(`/api/clientes/${c.id}/reactivar`, null).subscribe({
      next: (r) => this.cliente.set(r),
      error: (e) => this.error.set(mensajeError(e)),
    });
  }
}
