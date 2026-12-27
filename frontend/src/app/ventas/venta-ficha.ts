import { CurrencyPipe, DatePipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Component, inject, input, OnInit, signal, viewChild } from '@angular/core';
import { RouterLink } from '@angular/router';

import { CompartirDialogo, recienConfirmado } from '../comprobante/compartir-dialogo';
import { Renglones } from '../compartido/renglones';
import { Saldo } from '../compartido/saldo';
import { mensajeError } from '../core/errores';
import { Boleta } from '../core/modelos';
import { Sesion } from '../core/sesion';
import { MEDIOS } from '../cuenta/medio-pago';

@Component({
  selector: 'app-venta-ficha',
  imports: [CurrencyPipe, DatePipe, RouterLink, Renglones, Saldo, CompartirDialogo],
  template: `
    @if (error()) {
      <p class="aviso-error" role="alert">{{ error() }}</p>
    }
    @if (venta(); as v) {
      <div class="cabecera">
        <div>
          <h1>Boleta {{ v.id }}</h1>
          <p class="suave">{{ v.fecha | date: 'dd/MM/yyyy HH:mm' }}</p>
        </div>
        @if (!v.anuladaEn) {
          <div class="acciones">
            <button type="button" class="boton" (click)="compartir().abrir(v)">Compartir</button>
            @if (sesion.esAdmin()) {
              <button type="button" class="boton secundario" [disabled]="anulando()" (click)="anular(v)">Anular venta</button>
            }
          </div>
        }
      </div>
      @if (v.anuladaEn) {
        <p class="aviso-error">
          Anulada el {{ v.anuladaEn | date: 'dd/MM/yyyy HH:mm' }} por {{ v.anuladaPor }}. Motivo: {{ v.motivoAnulacion }}
        </p>
      }
      <p>
        Cliente: <a [routerLink]="['/clientes', v.clienteId]">{{ v.cliente }}</a><br />
        Vendedor: {{ v.vendedor }}
        @if (v.pedidoId) {
          <br />Pedido: <a [routerLink]="['/pedidos', v.pedidoId]">{{ v.pedidoId }}</a>
        }
      </p>
      @if (v.fueraDeStock) {
        <p class="aviso">Vendida fuera de stock.{{ v.motivoSinStock ? ' Motivo: ' + v.motivoSinStock : '' }}</p>
      }
      <app-renglones [items]="v.items" [total]="v.total" />
      <dl>
        <div><dt>Total del día</dt><dd>{{ v.total | currency: 'ARS' : 'symbol-narrow' }}</dd></div>
        <div>
          <dt>{{ v.saldoAnterior < 0 ? 'Saldo a favor anterior' : 'Deuda anterior' }}{{ v.saldoAnterior > 0 && !v.incluyeDeuda ? ' (no sumada al cobro)' : '' }}</dt>
          <dd>{{ abs(v.saldoAnterior) | currency: 'ARS' : 'symbol-narrow' }}</dd>
        </div>
        <div class="grande"><dt>Total a cobrar</dt><dd>{{ v.totalACobrar | currency: 'ARS' : 'symbol-narrow' }}</dd></div>
        <div><dt>Monto pagado{{ v.medio ? ' (' + medios[v.medio].toLowerCase() + ')' : '' }}</dt><dd>{{ v.pagado | currency: 'ARS' : 'symbol-narrow' }}</dd></div>
        <div><dt>Saldo restante</dt><dd><app-saldo [valor]="v.saldoPosterior" /></dd></div>
      </dl>
      @if (v.latitud !== null) {
        <a [href]="'https://www.google.com/maps/search/?api=1&query=' + v.latitud + ',' + v.longitud" target="_blank" rel="noopener">Ver dónde se hizo</a>
      }
    } @else if (!error()) {
      <p class="suave">Cargando…</p>
    }
    <app-compartir-dialogo />
  `,
  styles: `
    :host { display: grid; gap: 1rem; max-width: 40rem; }
    dl { display: grid; gap: .5rem; margin: 0; }
    dl div { display: flex; justify-content: space-between; gap: 1rem; }
    dd { margin: 0; text-align: right; }
    .grande { font-size: 1.25rem; font-weight: 700; }
    a:not(.boton) { color: var(--primario); }
  `,
})
export class VentaFicha implements OnInit {
  readonly id = input.required<string>();

  private readonly http = inject(HttpClient);
  protected readonly sesion = inject(Sesion);
  protected readonly compartir = viewChild.required(CompartirDialogo);
  protected readonly venta = signal<Boleta | null>(null);
  protected readonly anulando = signal(false);
  protected readonly error = signal('');
  protected readonly medios = MEDIOS;
  protected readonly abs = Math.abs;

  ngOnInit(): void {
    this.http.get<Boleta>(`/api/ventas/${this.id()}`).subscribe({
      next: (v) => {
        this.venta.set(v);
        if (recienConfirmado()) this.compartir().abrir(v, true);
      },
      error: (e) => this.error.set(mensajeError(e)),
    });
  }

  protected anular(v: Boleta): void {
    const motivo = prompt('Se devuelve el stock y se deshacen la deuda y el pago de esta venta. ¿Por qué la anulás?')?.trim();
    if (!motivo) return;
    this.anulando.set(true);
    this.http.post<Boleta>(`/api/ventas/${v.id}/anular`, { motivo }).subscribe({
      next: (r) => {
        this.venta.set(r);
        this.error.set('');
        this.anulando.set(false);
      },
      error: (e) => {
        this.error.set(mensajeError(e));
        this.anulando.set(false);
      },
    });
  }
}
