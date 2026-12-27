import { HttpClient } from '@angular/common/http';
import { Component, DestroyRef, inject, input, OnInit, signal, viewChild } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { auditTime, filter, forkJoin } from 'rxjs';

import { mensajeError } from '../core/errores';
import { StockProducto, Vehiculo } from '../core/modelos';
import { TiempoReal } from '../core/tiempo-real';
import { MovimientoDialogo } from './movimiento-dialogo';
import { MovimientosStock } from './movimientos-stock';
import { VehiculoDialogo } from './vehiculo-dialogo';

@Component({
  selector: 'app-vehiculo-ficha',
  imports: [MovimientoDialogo, MovimientosStock, VehiculoDialogo],
  template: `
    @if (error()) {
      <p class="aviso-error" role="alert">{{ error() }}</p>
    }
    @if (vehiculo(); as v) {
      <div class="cabecera">
        <div>
          <h1>{{ v.patente }}</h1>
          <p class="suave">
            {{ v.descripcion }}{{ v.descripcion ? '. ' : '' }}{{ v.activo ? (v.vendedor ?? 'Sin vendedor') : 'Inactivo' }}
          </p>
        </div>
        <div class="acciones">
          @if (v.activo) {
            <button type="button" class="boton" (click)="movimiento().abrir()">Registrar movimiento</button>
            <button type="button" class="boton secundario" (click)="edicion().abrir(v)">Editar</button>
          }
          <button type="button" class="boton secundario" (click)="cambiarEstado(v)">
            {{ v.activo ? 'Desactivar' : 'Activar' }}
          </button>
        </div>
      </div>

      <section>
        <h2>Stock ahora</h2>
        <ul class="lista">
          @for (s of stock(); track s.productoId) {
            <li>
              <span>{{ s.producto }}</span>
              <strong [class.debe]="s.cantidad < 0">{{ s.cantidad }}</strong>
            </li>
          } @empty {
            <li class="suave">El vehículo está vacío.</li>
          }
        </ul>
      </section>

      <section>
        <h2>Movimientos</h2>
        <app-movimientos-stock [vehiculoId]="v.id" />
      </section>

      <app-movimiento-dialogo [vehiculoId]="v.id" [stock]="stock()" (registrado)="cargar()" />
      <app-vehiculo-dialogo (guardado)="cargar()" />
    } @else if (!error()) {
      <p class="suave">Cargando…</p>
    }
  `,
  styles: `
    :host, section { display: grid; gap: 1.25rem; }
    section { gap: .6rem; }
    li { display: flex; justify-content: space-between; align-items: center; gap: 1rem; padding: .75rem 1rem; overflow-wrap: anywhere; }
  `,
})
export class VehiculoFicha implements OnInit {
  readonly id = input.required<string>();

  private readonly http = inject(HttpClient);
  private readonly destruir = inject(DestroyRef);
  private readonly tiempoReal = inject(TiempoReal);
  protected readonly movimiento = viewChild.required(MovimientoDialogo);
  private readonly movimientos = viewChild(MovimientosStock);
  protected readonly edicion = viewChild.required(VehiculoDialogo);

  protected readonly vehiculo = signal<Vehiculo | null>(null);
  protected readonly stock = signal<StockProducto[]>([]);
  protected readonly error = signal('');

  ngOnInit(): void {
    this.cargar();
    this.tiempoReal
      .escuchar<{ vehiculoId: number }>('/topic/admin/stock')
      .pipe(
        filter((c) => !c || c.vehiculoId === +this.id()),
        auditTime(300),
        takeUntilDestroyed(this.destruir),
      )
      .subscribe(() => this.cargar());
  }

  protected cargar(): void {
    const url = `/api/vehiculos/${this.id()}`;
    this.movimientos()?.cargar();
    forkJoin({
      vehiculo: this.http.get<Vehiculo>(url),
      stock: this.http.get<StockProducto[]>(`${url}/stock`),
    }).subscribe({
      next: (r) => {
        this.vehiculo.set(r.vehiculo);
        this.stock.set(r.stock);
        this.error.set('');
      },
      error: (e) => this.error.set(mensajeError(e)),
    });
  }

  protected cambiarEstado(v: Vehiculo): void {
    if (v.activo && !confirm(`¿Desactivar ${v.patente}? Queda sin vendedor asignado.`)) return;
    this.http.patch(`/api/vehiculos/${v.id}/estado`, { activo: !v.activo }).subscribe({
      next: () => this.cargar(),
      error: (e) => this.error.set(mensajeError(e)),
    });
  }
}
