import { HttpClient } from '@angular/common/http';
import { Component, computed, effect, inject, model, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Subscription } from 'rxjs';

import { mensajeError } from '../core/errores';
import { DiasCliente, Vendedor } from '../core/modelos';
import { Sesion } from '../core/sesion';
import { normalizar } from '../core/texto';
import { DiasVisita } from './dias-visita';
import { DIAS } from './selector-dias';

/** Qué días se visita a cada cliente de un vendedor. */
@Component({
  selector: 'app-semana',
  imports: [FormsModule, RouterLink, DiasVisita],
  template: `
    <div>
      <h1>Días de visita</h1>
      <p class="suave">Tocá los días en que se visita a cada cliente. Esos días aparece solo en la ruta.</p>
    </div>
    <div class="filtros">
      @if (sesion.esAdmin()) {
        <label class="campo">
          Vendedor
          <select [ngModel]="vendedor() ?? ''" (ngModelChange)="vendedor.set($event)">
            <option value="">Elegí un vendedor</option>
            @for (v of vendedores(); track v.id) {
              <option [value]="v.id">{{ v.nombre }}</option>
            }
          </select>
        </label>
      }
      <label class="campo">
        Buscar
        <input type="search" placeholder="Nombre o dirección" [(ngModel)]="buscar" />
      </label>
      <label class="campo">
        Mostrar
        <select [(ngModel)]="filtro">
          <option value="">Todos ({{ clientes()?.length ?? 0 }})</option>
          <option value="0">Sin días ({{ cantidad(0) }})</option>
          @for (d of dias; track d) {
            <option [value]="$index + 1">{{ d }} ({{ cantidad($index + 1) }})</option>
          }
        </select>
      </label>
    </div>
    @if (error()) {
      <p class="aviso-error" role="alert">{{ error() }}</p>
    }
    @if (clientes()) {
      <ul class="lista">
        @for (c of visibles(); track c.clienteId) {
          <li>
            <span class="datos">
              <a [routerLink]="['/clientes', c.clienteId]"><strong>{{ c.cliente }}</strong></a>
              <span class="suave">{{ c.direccion }}</span>
            </span>
            <app-dias-visita [dato]="c" (cambiado)="cambiar($event)" />
          </li>
        } @empty {
          <li class="suave">{{ clientes()!.length ? 'Ningún cliente coincide.' : 'Todavía no hay clientes.' }}</li>
        }
      </ul>
    } @else if (!error()) {
      <p class="suave">{{ sesion.esAdmin() && !vendedor() ? 'Elegí un vendedor para ver sus clientes.' : 'Cargando…' }}</p>
    }
  `,
  styles: `
    :host { display: grid; gap: 1.25rem; }
    .filtros { display: flex; flex-wrap: wrap; gap: .75rem; }
    .filtros .campo { flex: 1 1 10rem; max-width: 22rem; }
    li { display: flex; flex-wrap: wrap; justify-content: space-between; align-items: center; gap: .6rem 1rem; padding: .8rem 1rem; }
    .datos { flex: 1 1 14rem; }
    app-dias-visita { flex: 0 1 25rem; min-width: min(100%, 18rem); }
    a { color: inherit; }
  `,
})
export class Semana {
  private readonly http = inject(HttpClient);
  protected readonly sesion = inject(Sesion);
  protected readonly dias = DIAS;
  /** También llega en la dirección, desde la lista de vendedores. */
  readonly vendedor = model<string>();
  protected readonly vendedores = signal<Vendedor[]>([]);
  protected readonly buscar = signal('');
  protected readonly filtro = signal('');
  protected readonly clientes = signal<DiasCliente[] | null>(null);
  protected readonly error = signal('');
  protected readonly visibles = computed(() => {
    const texto = normalizar(this.buscar());
    const filtro = this.filtro();
    return (this.clientes() ?? []).filter(
      (c) => normalizar(`${c.cliente} ${c.direccion}`).includes(texto) && (filtro === '' || this.toca(c, +filtro)),
    );
  });
  private pedido?: Subscription;

  constructor() {
    effect(() => {
      const vendedor = this.vendedor();
      this.pedido?.unsubscribe();
      this.clientes.set(null);
      this.error.set('');
      if (this.sesion.esAdmin() && !vendedor) return;
      this.pedido = this.http.get<DiasCliente[]>('/api/rutas/dias', { params: vendedor ? { vendedor } : {} }).subscribe({
        next: (c) => this.clientes.set(c),
        error: (e) => this.error.set(mensajeError(e)),
      });
    });
    if (this.sesion.esAdmin()) {
      this.http.get<Vendedor[]>('/api/vendedores').subscribe({
        next: (v) => this.vendedores.set(v),
        error: (e) => this.error.set(mensajeError(e)),
      });
    }
  }

  protected cambiar(nuevo: DiasCliente): void {
    this.clientes.update((lista) => lista!.map((c) => (c.clienteId === nuevo.clienteId ? nuevo : c)));
  }

  /** Con 0, los que no tienen ningún día. */
  private toca(c: DiasCliente, dia: number): boolean {
    return dia ? c.dias.includes(dia) : !c.dias.length;
  }

  protected cantidad(dia: number): number {
    return (this.clientes() ?? []).filter((c) => this.toca(c, dia)).length;
  }
}
