import { CurrencyPipe, DatePipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Component, inject, input, OnInit, signal, viewChild } from '@angular/core';
import { RouterLink } from '@angular/router';

import { Saldo } from '../compartido/saldo';
import { CompartirDialogo } from '../comprobante/compartir-dialogo';
import { mensajeError } from '../core/errores';
import { Listado } from '../core/listado';
import { Boleta, Historial, MovimientoCuenta, Pedido } from '../core/modelos';

const ESTADOS = { PENDIENTE: 'Pendiente', ENTREGADO: 'Entregado', CANCELADO: 'Cancelado', ANULADO: 'Anulado' };
const TIPOS_CUENTA = { VENTA: 'Venta', PAGO: 'Pago', ANULACION_VENTA: 'Venta anulada', ANULACION_PAGO: 'Pago anulado' };

@Component({
  selector: 'app-historial-cliente',
  imports: [CurrencyPipe, DatePipe, RouterLink, Saldo, CompartirDialogo],
  template: `
    <div class="acciones">
      <button type="button" class="boton" [class.secundario]="verCuenta()" [attr.aria-pressed]="!verCuenta()" (click)="verCuenta.set(false)">Historial</button>
      <button type="button" class="boton" [class.secundario]="!verCuenta()" [attr.aria-pressed]="verCuenta()" (click)="abrirCuenta()">Cuenta corriente</button>
    </div>
    @let lista = verCuenta() ? cuenta : historial;
    @if (lista.error()) {
      <p class="aviso-error" role="alert">{{ lista.error() }}</p>
    }
    @if (verCuenta()) {
      <ul class="lista">
        @for (m of cuenta.items(); track m.id) {
          <li>
            <span class="datos">
              @if (m.ventaId) {
                <a [routerLink]="['/ventas', m.ventaId]">{{ tiposCuenta[m.tipo] }}, boleta {{ m.ventaId }}</a>
              } @else {
                <span>{{ tiposCuenta[m.tipo] }}</span>
              }
              <span class="suave">{{ m.fecha | date: 'dd/MM/yyyy HH:mm' }}, {{ m.usuario }}</span>
            </span>
            <span class="datos derecha">
              <strong>{{ m.importe > 0 ? '+' : '−' }}{{ (m.importe > 0 ? m.importe : -m.importe) | currency: 'ARS' : 'symbol-narrow' }}</strong>
              <app-saldo [valor]="m.saldoResultante" />
            </span>
          </li>
        } @empty {
          <li class="suave">{{ cuenta.cargando() ? 'Cargando…' : 'Todavía no hay movimientos.' }}</li>
        }
      </ul>
    } @else {
      <ul class="lista">
        @for (h of historial.items(); track h.tipo + h.id) {
          <li>
            <span class="datos">
              @switch (h.tipo) {
                @case ('PEDIDO') { <a [routerLink]="['/pedidos', h.id]">Pedido {{ h.id }}</a> }
                @case ('VENTA') { <a [routerLink]="['/ventas', h.id]">Boleta {{ h.id }}</a> }
                @case ('PAGO') { <span>Pago</span> }
              }
              <span class="suave">{{ h.fecha | date: 'dd/MM/yyyy HH:mm' }}, {{ h.vendedor }}</span>
              @if (h.estado) {
                <span class="suave">{{ estados[h.estado] }}</span>
              }
            </span>
            <span class="datos derecha">
              <strong [class.tachado]="h.estado === 'ANULADO' || h.estado === 'CANCELADO'">{{ h.importe | currency: 'ARS' : 'symbol-narrow' }}</strong>
              @if (h.pagado !== null) {
                <span class="suave">Pagó {{ h.pagado | currency: 'ARS' : 'symbol-narrow' }}</span>
              }
              @if (compartible(h)) {
                <button type="button" class="boton secundario" (click)="abrirCompartir(h)">Compartir</button>
              }
            </span>
          </li>
        } @empty {
          <li class="suave">{{ historial.cargando() ? 'Cargando…' : 'Todavía no hay pedidos, boletas ni pagos.' }}</li>
        }
      </ul>
    }
    @if (lista.hayMas()) {
      <button type="button" class="boton secundario" [disabled]="lista.cargando()" (click)="lista.verMas()">Ver más</button>
    }
    @if (error()) {
      <p class="aviso-error" role="alert">{{ error() }}</p>
    }
    <app-compartir-dialogo />
  `,
  styles: `
    :host { display: grid; gap: .75rem; }
    li { display: flex; justify-content: space-between; align-items: center; gap: 1rem; padding: .75rem 1rem; }
    a { color: var(--primario); }
  `,
})
export class HistorialCliente implements OnInit {
  readonly clienteId = input.required<number>();

  private readonly http = inject(HttpClient);
  protected readonly historial = new Listado<Historial>(this.http, () => `/api/clientes/${this.clienteId()}/historial`);
  protected readonly cuenta = new Listado<MovimientoCuenta>(this.http, () => `/api/clientes/${this.clienteId()}/cuenta`);
  private readonly compartir = viewChild.required(CompartirDialogo);
  protected readonly error = signal('');
  protected readonly verCuenta = signal(false);
  protected readonly estados = ESTADOS;
  protected readonly tiposCuenta = TIPOS_CUENTA;

  ngOnInit(): void {
    this.historial.filtrar();
  }

  recargar(): void {
    this.historial.filtrar();
    if (this.verCuenta()) this.cuenta.filtrar();
  }

  /** De un pedido entregado se comparte su boleta. */
  protected compartible(h: Historial): boolean {
    return (h.tipo === 'VENTA' && !h.estado) || (h.tipo === 'PEDIDO' && h.estado === 'PENDIENTE');
  }

  protected abrirCompartir(h: Historial): void {
    this.error.set('');
    this.http.get<Boleta | Pedido>(`/api/${h.tipo === 'VENTA' ? 'ventas' : 'pedidos'}/${h.id}`).subscribe({
      next: (d) => this.compartir().abrir(d),
      error: (e) => this.error.set(mensajeError(e)),
    });
  }

  protected abrirCuenta(): void {
    this.verCuenta.set(true);
    this.cuenta.filtrar();
  }
}
