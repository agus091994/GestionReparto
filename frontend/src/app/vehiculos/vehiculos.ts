import { HttpClient } from '@angular/common/http';
import { Component, inject, signal, viewChild } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { auditTime } from 'rxjs';

import { mensajeError } from '../core/errores';
import { Vehiculo } from '../core/modelos';
import { TiempoReal } from '../core/tiempo-real';
import { VehiculoDialogo } from './vehiculo-dialogo';

@Component({
  selector: 'app-vehiculos',
  imports: [RouterLink, VehiculoDialogo],
  template: `
    <div class="cabecera">
      <h1>Vehículos</h1>
      <button type="button" class="boton" (click)="dialogo().abrir(null)">Nuevo vehículo</button>
    </div>
    @if (error()) {
      <p class="aviso-error" role="alert">{{ error() }}</p>
    }
    @if (vehiculos(); as lista) {
      @if (lista.length) {
        <ul class="lista">
          @for (v of lista; track v.id) {
            <li>
              <a [routerLink]="['/vehiculos', v.id]">
                <span class="datos">
                  <strong>{{ v.patente }}</strong>
                  @if (v.descripcion) {
                    <span class="suave">{{ v.descripcion }}</span>
                  }
                  <span class="suave">{{ v.activo ? (v.vendedor ?? 'Sin vendedor') : 'Inactivo' }}</span>
                </span>
                <span class="stock">
                  {{ v.unidades }} unidades
                  @if (v.productosEnNegativo) {
                    <span class="debe">{{ v.productosEnNegativo }} en negativo</span>
                  }
                </span>
              </a>
            </li>
          }
        </ul>
      } @else {
        <p class="suave">Todavía no hay vehículos. Cargá el primero con "Nuevo vehículo".</p>
      }
    } @else if (!error()) {
      <p class="suave">Cargando…</p>
    }
    <app-vehiculo-dialogo (guardado)="cargar()" />
  `,
  styles: `
    :host { display: grid; gap: 1.25rem; }
    li a { display: flex; justify-content: space-between; align-items: center; gap: 1rem; padding: .9rem 1rem; color: inherit; text-decoration: none; }
    li a:hover { background: var(--primario-suave); }
    .datos, .stock { display: grid; }
    .stock { text-align: right; }
  `,
})
export class Vehiculos {
  private readonly http = inject(HttpClient);
  protected readonly dialogo = viewChild.required(VehiculoDialogo);
  protected readonly vehiculos = signal<Vehiculo[] | null>(null);
  protected readonly error = signal('');

  constructor() {
    this.cargar();
    inject(TiempoReal)
      .escuchar('/topic/admin/stock')
      .pipe(auditTime(300), takeUntilDestroyed())
      .subscribe(() => this.cargar());
  }

  protected cargar(): void {
    this.http.get<Vehiculo[]>('/api/vehiculos').subscribe({
      next: (v) => {
        this.vehiculos.set(v);
        this.error.set('');
      },
      error: (e) => this.error.set(mensajeError(e)),
    });
  }
}
