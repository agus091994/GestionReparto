import { DatePipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Component, effect, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { auditTime } from 'rxjs';

import { Listado } from '../core/listado';
import { Alerta, CAUSAS } from '../core/modelos';
import { TiempoReal } from '../core/tiempo-real';

@Component({
  selector: 'app-alertas',
  imports: [DatePipe, FormsModule, RouterLink],
  template: `
    <div class="cabecera">
      <h1>Alertas de stock</h1>
      <a class="boton secundario" routerLink="/alertas/reporte">Ver diferencias</a>
    </div>
    <label class="campo">
      Mostrar
      <select [(ngModel)]="estado">
        <option value="PENDIENTE">Pendientes</option>
        <option value="RESUELTA">Resueltas</option>
      </select>
    </label>
    @if (lista.error()) {
      <p class="aviso-error" role="alert">{{ lista.error() }}</p>
    }
    @if (lista.items().length) {
      <ul class="lista enlaces">
        @for (a of lista.items(); track a.id) {
          <li>
            <a [routerLink]="['/alertas', a.id]">
              <span class="datos">
                <strong>{{ a.producto }}</strong>
                <span class="suave">{{ a.vendedor }}, {{ a.vehiculo }}</span>
                <span class="suave">{{ a.cliente }}, {{ a.fecha | date: 'dd/MM/yyyy HH:mm' }}</span>
                @if (a.causa) {
                  <span>{{ causas[a.causa] }}</span>
                }
              </span>
              <span class="datos derecha">
                <strong class="debe">{{ a.diferencia }}</strong>
                <span class="suave">Había {{ a.stockPrevio }}, vendió {{ a.cantidad }}</span>
              </span>
            </a>
          </li>
        }
      </ul>
    } @else if (!lista.cargando() && !lista.error()) {
      <p class="suave">
        {{ estado() === 'PENDIENTE' ? 'No hay alertas pendientes.' : 'Todavía no se resolvió ninguna alerta.' }}
      </p>
    }
    @if (lista.cargando() && !lista.items().length) {
      <p class="suave">Cargando…</p>
    } @else if (lista.hayMas()) {
      <button type="button" class="boton secundario" [disabled]="lista.cargando()" (click)="lista.verMas()">Ver más</button>
    }
  `,
  styles: `
    :host { display: grid; gap: 1.25rem; }
    .campo { max-width: 16rem; }
    .derecha { flex: 0 1 auto; }
  `,
})
export class Alertas {
  protected readonly causas = CAUSAS;
  protected readonly estado = signal('PENDIENTE');
  protected readonly lista = new Listado<Alerta>(inject(HttpClient), () => '/api/alertas');

  constructor() {
    effect(() => this.lista.filtrar({ estado: this.estado() }));
    inject(TiempoReal)
      .escuchar('/topic/admin/alertas')
      .pipe(auditTime(300), takeUntilDestroyed())
      .subscribe(() => this.lista.filtrar());
  }
}
