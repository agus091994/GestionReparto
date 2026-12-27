import { CurrencyPipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';

import { mensajeError } from '../core/errores';
import { Deudores as Datos, Vendedor } from '../core/modelos';
import { Sesion } from '../core/sesion';

@Component({
  selector: 'app-deudores',
  imports: [CurrencyPipe, FormsModule, RouterLink],
  template: `
    <h1>Deudores</h1>
    @if (sesion.esAdmin()) {
      <label class="campo">
        Vendedor
        <select [(ngModel)]="vendedor" (ngModelChange)="cargar()">
          <option value="">Todos</option>
          @for (v of vendedores(); track v.id) {
            <option [value]="v.id">{{ v.nombre }}</option>
          }
        </select>
      </label>
    }
    @if (error()) {
      <p class="aviso-error" role="alert">{{ error() }}</p>
    }
    @if (datos(); as d) {
      @if (d.clientes.length) {
        <p class="total">Total adeudado: <strong>{{ d.total | currency: 'ARS' : 'symbol-narrow' }}</strong></p>
        <ul class="lista enlaces">
          @for (c of d.clientes; track c.id) {
            <li>
              <a [routerLink]="['/clientes', c.id]">
                <span class="datos">
                  <strong>{{ c.nombre }}</strong>
                  @if (sesion.esAdmin()) {
                    <span class="suave">{{ c.vendedor }}</span>
                  }
                </span>
                <span class="debe">{{ c.saldo | currency: 'ARS' : 'symbol-narrow' }}</span>
              </a>
            </li>
          }
        </ul>
      } @else {
        <p class="suave">Nadie debe nada.</p>
      }
    } @else if (!error()) {
      <p class="suave">Cargando…</p>
    }
  `,
  styles: `:host { display: grid; gap: 1.25rem; } .total { font-size: 1.25rem; }`,
})
export class Deudores {
  private readonly http = inject(HttpClient);
  protected readonly sesion = inject(Sesion);
  protected readonly datos = signal<Datos | null>(null);
  protected readonly vendedor = signal('');
  protected readonly vendedores = signal<Vendedor[]>([]);
  protected readonly error = signal('');

  constructor() {
    this.cargar();
    if (this.sesion.esAdmin()) {
      this.http.get<Vendedor[]>('/api/vendedores').subscribe({ next: (v) => this.vendedores.set(v), error: () => undefined });
    }
  }

  protected cargar(): void {
    const params: Record<string, string> = this.vendedor() ? { vendedor: this.vendedor() } : {};
    this.http.get<Datos>('/api/deudores', { params }).subscribe({
      next: (d) => {
        this.datos.set(d);
        this.error.set('');
      },
      error: (e) => this.error.set(mensajeError(e)),
    });
  }
}
