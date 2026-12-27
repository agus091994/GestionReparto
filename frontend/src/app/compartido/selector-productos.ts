import { CurrencyPipe } from '@angular/common';
import { Component, computed, input, model, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';

import { normalizar } from '../core/texto';

export interface ProductoElegible {
  id: number;
  nombre: string;
  precio: number;
  miniatura: string | null;
  /** Null si no corresponde mostrarlo. */
  stock: number | null;
}

export type Cantidades = Record<number, number>;

@Component({
  selector: 'app-selector-productos',
  imports: [CurrencyPipe, FormsModule],
  template: `
    <label class="campo">
      Buscar producto
      <input type="search" [ngModelOptions]="{ standalone: true }" [(ngModel)]="buscar" />
    </label>
    <ul class="lista">
      @for (p of visibles(); track p.id) {
        <li>
          <img [src]="p.miniatura ?? 'producto.svg'" alt="" loading="lazy" />
          <span class="datos">
            <strong>{{ p.nombre }}</strong>
            <span>{{ p.precio | currency: 'ARS' : 'symbol-narrow' }}</span>
            @if (p.stock !== null) {
              <span class="stock" [class.debe]="p.stock < cantidad(p.id) || p.stock <= 0">En tu vehículo: {{ p.stock }}</span>
            }
          </span>
          <span class="pasos">
            <button type="button" [attr.aria-label]="'Quitar uno: ' + p.nombre" [disabled]="!cantidad(p.id)" (click)="poner(p.id, cantidad(p.id) - 1)">−</button>
            <input
              type="number"
              inputmode="numeric"
              min="0"
              step="1"
              placeholder="0"
              [attr.aria-label]="'Cantidad: ' + p.nombre"
              [ngModelOptions]="{ standalone: true }"
              [ngModel]="cantidad(p.id) || null"
              (ngModelChange)="poner(p.id, $event)"
            />
            <button type="button" [attr.aria-label]="'Agregar uno: ' + p.nombre" (click)="poner(p.id, cantidad(p.id) + 1)">+</button>
          </span>
        </li>
      } @empty {
        <li class="suave">No hay productos para mostrar.</li>
      }
    </ul>
  `,
  styles: `
    :host { display: grid; gap: .75rem; }
    ul { max-height: 60dvh; overflow-y: auto; }
    li { display: flex; flex-wrap: wrap; align-items: center; gap: .5rem .75rem; padding: .6rem .75rem; }
    img { width: 3rem; height: 3rem; object-fit: cover; border-radius: 6px; }
    .datos { display: grid; flex: 1 1 7rem; line-height: 1.35; overflow-wrap: anywhere; }
    .stock { font-size: .9rem; }
    .pasos { display: flex; margin-left: auto; }
    .pasos button, .pasos input { width: 44px; height: var(--toque); border: 1px solid var(--borde-campo); background: #fff; color: inherit; font: inherit; font-size: 1.15rem; text-align: center; }
    .pasos button { cursor: pointer; color: var(--primario); font-weight: 700; }
    .pasos button:first-child { border-radius: var(--radio) 0 0 var(--radio); }
    .pasos button:last-child { border-radius: 0 var(--radio) var(--radio) 0; }
    .pasos button:disabled { color: var(--borde-campo); cursor: default; }
    .pasos input { width: 3.5rem; border-inline: 0; appearance: textfield; }
    .pasos input::-webkit-inner-spin-button { appearance: none; }
  `,
})
export class SelectorProductos {
  readonly productos = input.required<ProductoElegible[]>();
  readonly cantidades = model.required<Cantidades>();

  protected readonly buscar = signal('');
  protected readonly visibles = computed(() => {
    const texto = normalizar(this.buscar());
    return this.productos().filter((p) => normalizar(p.nombre).includes(texto));
  });

  protected cantidad(id: number): number {
    return this.cantidades()[id] ?? 0;
  }

  protected poner(id: number, cantidad: number | null): void {
    const { [id]: _, ...resto } = this.cantidades();
    const entera = Math.min(Math.trunc(cantidad ?? 0), 100_000);
    this.cantidades.set(entera > 0 ? { ...resto, [id]: entera } : resto);
  }
}
