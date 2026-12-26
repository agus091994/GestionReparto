import { CurrencyPipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Component, computed, inject, signal, viewChild } from '@angular/core';
import { FormsModule } from '@angular/forms';

import { mensajeError } from '../core/errores';
import { MiStock, Producto } from '../core/modelos';
import { Sesion } from '../core/sesion';
import { normalizar } from '../core/texto';
import { ProductoDialogo } from './producto-dialogo';

@Component({
  selector: 'app-productos',
  imports: [CurrencyPipe, FormsModule, ProductoDialogo],
  template: `
    <div class="cabecera">
      <h1>Productos</h1>
      @if (sesion.esAdmin()) {
        <button type="button" class="boton" (click)="dialogo()?.abrir(null)">Nuevo producto</button>
      }
    </div>
    <label class="campo">
      Buscar
      <input type="search" placeholder="Nombre o descripción" [(ngModel)]="buscar" />
    </label>
    @if (miStock() && !miStock()?.patente) {
      <p class="suave">No tenés un vehículo asignado: pedíselo al administrador para ver tu stock.</p>
    }
    @if (error()) {
      <p class="aviso-error" role="alert">{{ error() }}</p>
    }
    @if (cargando()) {
      <p class="suave">Cargando…</p>
    } @else if (!error() && !visibles().length) {
      <p class="suave">
        {{ buscar().trim() ? 'Ningún producto coincide con la búsqueda.' : 'Todavía no hay productos.' }}
      </p>
    }
    <ul>
      @for (p of visibles(); track p.id) {
        <li [class.inactivo]="!p.activo">
          <img [src]="p.miniatura ?? 'producto.svg'" alt="" loading="lazy" />
          <div class="datos">
            <strong>{{ p.nombre }}</strong>
            <span class="precio">{{ p.precio | currency: 'ARS' : 'symbol-narrow' }}</span>
            @if (miStock()?.patente) {
              <span [class.debe]="cantidad(p) <= 0">En tu vehículo: {{ cantidad(p) }}</span>
            }
            @if (p.descripcion) {
              <span class="suave">{{ p.descripcion }}</span>
            }
            @if (!p.activo) {
              <span class="suave">Inactivo</span>
            }
          </div>
          @if (sesion.esAdmin()) {
            <button type="button" class="boton secundario" (click)="dialogo()?.abrir(p)">Editar</button>
          }
        </li>
      }
    </ul>
    @if (sesion.esAdmin()) {
      <app-producto-dialogo (cambio)="cargar()" />
    }
  `,
  styles: `
    :host { display: grid; gap: 1.25rem; }
    ul { display: grid; grid-template-columns: repeat(auto-fill, minmax(min(100%, 10.5rem), 1fr)); gap: .75rem; margin: 0; padding: 0; list-style: none; }
    li { display: flex; flex-direction: column; overflow: hidden; background: var(--panel); border: 1px solid var(--linea); border-radius: var(--radio); }
    img { width: 100%; aspect-ratio: 4 / 3; object-fit: cover; }
    .datos { display: grid; flex: 1; align-content: start; padding: .75rem; overflow-wrap: anywhere; }
    .precio { font-size: 1.15rem; font-weight: 700; color: var(--primario); }
    .inactivo img, .inactivo .datos { opacity: .6; }
    li .boton { margin: 0 .75rem .75rem; }
  `,
})
export class Productos {
  private readonly http = inject(HttpClient);
  protected readonly sesion = inject(Sesion);
  protected readonly dialogo = viewChild(ProductoDialogo);

  private readonly productos = signal<Producto[]>([]);
  protected readonly miStock = signal<MiStock | null>(null);
  private readonly cantidades = computed(
    () => new Map(this.miStock()?.items.map((i) => [i.productoId, i.cantidad])),
  );
  protected readonly buscar = signal('');
  protected readonly cargando = signal(true);
  protected readonly error = signal('');
  protected readonly visibles = computed(() => {
    const texto = normalizar(this.buscar());
    return this.productos().filter((p) => normalizar(`${p.nombre} ${p.descripcion ?? ''}`).includes(texto));
  });

  constructor() {
    this.cargar();
    if (!this.sesion.esAdmin()) {
      this.http.get<MiStock>('/api/mi-vehiculo/stock').subscribe({
        next: (s) => this.miStock.set(s),
        error: (e) => this.error.set(mensajeError(e)),
      });
    }
  }

  protected cantidad(p: Producto): number {
    return this.cantidades().get(p.id) ?? 0;
  }

  protected cargar(): void {
    this.error.set('');
    this.http.get<Producto[]>('/api/productos').subscribe({
      next: (lista) => {
        this.productos.set(lista);
        this.cargando.set(false);
      },
      error: (e) => {
        this.error.set(mensajeError(e));
        this.cargando.set(false);
      },
    });
  }
}
