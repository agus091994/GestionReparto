import { DatePipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Component, inject, input, OnInit, signal, viewChild } from '@angular/core';
import { RouterLink } from '@angular/router';

import { CompartirDialogo, recienConfirmado } from '../comprobante/compartir-dialogo';
import { Renglones } from '../compartido/renglones';
import { mensajeError } from '../core/errores';
import { Pedido } from '../core/modelos';
import { Sesion } from '../core/sesion';

@Component({
  selector: 'app-pedido-ficha',
  imports: [DatePipe, RouterLink, Renglones, CompartirDialogo],
  template: `
    @if (error()) {
      <p class="aviso-error" role="alert">{{ error() }}</p>
    }
    @if (pedido(); as p) {
      <div class="cabecera">
        <div>
          <h1>Pedido {{ p.id }}</h1>
          <p class="suave">
            {{ p.estado === 'PENDIENTE' ? 'Pendiente' : p.estado === 'ENTREGADO' ? 'Entregado' : 'Cancelado' }}
          </p>
        </div>
        @if (p.estado === 'PENDIENTE') {
          <div class="acciones">
            @if (!sesion.esAdmin()) {
              <a class="boton" routerLink="/ventas/nueva" [queryParams]="{ pedido: p.id }">Entregar</a>
            }
            <button type="button" class="boton secundario" (click)="compartir().abrir(p)">Compartir</button>
            <a class="boton secundario" [routerLink]="['/pedidos', p.id, 'editar']">Editar</a>
            <button type="button" class="boton secundario" (click)="cancelar(p)">Cancelar pedido</button>
          </div>
        }
      </div>
      <p>
        Cliente: <a [routerLink]="['/clientes', p.clienteId]">{{ p.cliente }}</a><br />
        Dirección: {{ p.direccion }}<br />
        Entrega: {{ p.fechaEntrega | date: 'dd/MM/yyyy' }}<br />
        Lo tomó {{ p.creadoPor }} el {{ p.creadoEn | date: 'dd/MM/yyyy HH:mm' }}
        @if (p.entregadoPor) {
          <br />Lo entregó {{ p.entregadoPor }}
        }
        @if (p.ventaId) {
          <br /><a [routerLink]="['/ventas', p.ventaId]">Ver boleta {{ p.ventaId }}</a>
        }
      </p>
      <app-renglones [items]="p.items" [total]="p.total" />
    } @else if (!error()) {
      <p class="suave">Cargando…</p>
    }
    <app-compartir-dialogo />
  `,
  styles: `:host { display: grid; gap: 1rem; max-width: 40rem; } a:not(.boton) { color: var(--primario); }`,
})
export class PedidoFicha implements OnInit {
  readonly id = input.required<string>();

  private readonly http = inject(HttpClient);
  protected readonly sesion = inject(Sesion);
  protected readonly compartir = viewChild.required(CompartirDialogo);
  protected readonly pedido = signal<Pedido | null>(null);
  protected readonly error = signal('');

  ngOnInit(): void {
    this.http.get<Pedido>(`/api/pedidos/${this.id()}`).subscribe({
      next: (p) => {
        this.pedido.set(p);
        if (recienConfirmado() && p.estado === 'PENDIENTE') this.compartir().abrir(p, true);
      },
      error: (e) => this.error.set(mensajeError(e)),
    });
  }

  protected cancelar(p: Pedido): void {
    if (!confirm(`¿Cancelar el pedido ${p.id} de ${p.cliente}? No se puede deshacer.`)) return;
    this.http.post<Pedido>(`/api/pedidos/${p.id}/cancelar`, null).subscribe({
      next: (r) => this.pedido.set(r),
      error: (e) => this.error.set(mensajeError(e)),
    });
  }
}
