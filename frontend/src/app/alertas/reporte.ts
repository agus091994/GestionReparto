import { HttpClient } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { catchError, of, Subject, switchMap, tap } from 'rxjs';

import { FiltroPeriodo } from '../compartido/filtro-periodo';
import { mensajeError } from '../core/errores';
import { inicioDeMes } from '../core/fechas';
import { Filtros } from '../core/listado';
import { Diferencia } from '../core/modelos';

@Component({
  selector: 'app-reporte-diferencias',
  imports: [RouterLink, FiltroPeriodo],
  template: `
    <div class="cabecera">
      <h1>Diferencias de stock</h1>
      <a class="boton secundario" routerLink="/alertas">Ver alertas</a>
    </div>
    <p class="suave">Unidades vendidas que no figuraban en el vehículo. No cuenta las ventas anuladas.</p>
    <app-filtro-periodo [inicio]="desde" (cambio)="filtros.next($event)" />
    @if (error()) {
      <p class="aviso-error" role="alert">{{ error() }}</p>
    } @else if (filas(); as lista) {
      <ul class="lista">
        @for (d of lista; track d.vendedorId + '-' + d.productoId) {
          <li>
            <span class="datos">
              <strong>{{ d.vendedor }}</strong>
              <span>{{ d.producto }}</span>
            </span>
            <span class="datos derecha">
              <strong>{{ d.unidades }} {{ d.unidades === 1 ? 'unidad' : 'unidades' }}</strong>
              <span class="suave">
                {{ d.alertas }} {{ d.alertas === 1 ? 'alerta' : 'alertas' }}{{ d.pendientes ? ', ' + d.pendientes + ' sin resolver' : '' }}
              </span>
            </span>
          </li>
        } @empty {
          <li class="suave">No hubo diferencias en este período.</li>
        }
      </ul>
    } @else {
      <p class="suave">Cargando…</p>
    }
  `,
  styles: `
    :host { display: grid; gap: 1.25rem; }
    li { display: flex; justify-content: space-between; align-items: center; gap: 1rem; padding: .8rem 1rem; }
  `,
})
export class Reporte {
  private readonly http = inject(HttpClient);
  protected readonly desde = inicioDeMes();
  protected readonly filtros = new Subject<Filtros>();
  protected readonly error = signal('');
  protected readonly filas = toSignal(
    this.filtros.pipe(
      switchMap((params) =>
        this.http.get<Diferencia[]>('/api/alertas/reporte', { params }).pipe(
          tap(() => this.error.set('')),
          catchError((e) => {
            this.error.set(mensajeError(e));
            return of(null);
          }),
        ),
      ),
    ),
  );
}
