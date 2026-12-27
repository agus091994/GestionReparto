import { DatePipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Component, effect, inject, input, signal, untracked, viewChild } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { auditTime, merge, Subscription } from 'rxjs';

import { nuevaClave } from '../core/clave';
import { mensajeError } from '../core/errores';
import { Alerta, CausaAlerta, CAUSAS } from '../core/modelos';
import { TiempoReal } from '../core/tiempo-real';
import { MovimientosStock } from '../vehiculos/movimientos-stock';

@Component({
  selector: 'app-alerta-ficha',
  imports: [DatePipe, FormsModule, RouterLink, MovimientosStock],
  template: `
    @if (error()) {
      <p class="aviso-error" role="alert">{{ error() }}</p>
    }
    @if (alerta(); as a) {
      <div>
        <h1>{{ a.producto }}</h1>
        <p class="suave">Alerta {{ a.id }}, {{ a.fecha | date: 'dd/MM/yyyy HH:mm' }}</p>
      </div>
      <dl class="cuentas">
        <div><dt>Figuraba</dt><dd>{{ a.stockPrevio }}</dd></div>
        <div><dt>Vendió</dt><dd>{{ a.cantidad }}</dd></div>
        <div><dt>Diferencia</dt><dd class="debe">{{ a.diferencia }}</dd></div>
        <div><dt>Stock ahora</dt><dd>{{ a.stockActual }}</dd></div>
      </dl>
      <p>
        Vendedor: {{ a.vendedor }}<br />
        Vehículo: <a [routerLink]="['/vehiculos', a.vehiculoId]">{{ a.vehiculo }}</a><br />
        Cliente: <a [routerLink]="['/clientes', a.clienteId]">{{ a.cliente }}</a><br />
        Venta: <a [routerLink]="['/ventas', a.ventaId]">Boleta {{ a.ventaId }}</a><br />
        Motivo: {{ a.motivo ?? 'no indicó' }}
      </p>

      @if (a.causa) {
        <section class="resuelta">
          <h2>Resuelta</h2>
          <p>
            {{ causas[a.causa] }}{{ a.nota ? '. ' + a.nota : '' }}<br />
            {{ a.ajuste === null ? 'Sin ajuste de stock' : 'Ajuste de stock: ' + (a.ajuste > 0 ? '+' : '') + a.ajuste }}<br />
            <span class="suave">{{ a.resueltaPor }}, {{ a.resueltaEn | date: 'dd/MM/yyyy HH:mm' }}</span>
          </p>
        </section>
      } @else {
        <form class="formulario" (ngSubmit)="resolver(a)">
          <h2>Resolver</h2>
          <label class="campo">
            Causa
            <select name="causa" [(ngModel)]="causa">
              <option value="" disabled>Elegí la causa</option>
              @for (c of opciones; track c[0]) {
                <option [value]="c[0]">{{ c[1] }}</option>
              }
            </select>
          </label>
          <label class="campo">
            Nota (opcional)
            <textarea name="nota" rows="2" maxlength="250" [(ngModel)]="nota"></textarea>
          </label>
          <label class="campo">
            Ajuste de stock (opcional)
            <input type="number" step="1" name="ajuste" placeholder="Ej.: 3 suma, -3 resta" [(ngModel)]="ajuste" />
            <small>
              @if (ajuste()) {
                El vehículo pasa de {{ a.stockActual }} a {{ a.stockActual + ajuste()! }}.
              } @else {
                Dejalo vacío si el stock que figura está bien.
              }
            </small>
          </label>
          @if (errorForm()) {
            <p class="aviso-error" role="alert">{{ errorForm() }}</p>
          }
          <div class="acciones">
            <button class="boton" [disabled]="guardando()">{{ guardando() ? 'Guardando…' : 'Marcar como resuelta' }}</button>
          </div>
        </form>
      }

      <section>
        <h2>Últimos movimientos de {{ a.producto }} en {{ a.vehiculo }}</h2>
        <app-movimientos-stock [vehiculoId]="a.vehiculoId" [productoId]="a.productoId" [ventaId]="a.ventaId" />
      </section>
    } @else if (!error()) {
      <p class="suave">Cargando…</p>
    }
  `,
  styles: `
    :host { display: grid; gap: 1.25rem; max-width: 40rem; }
    section { display: grid; gap: .6rem; }
    a { color: var(--primario); }
    .cuentas { display: grid; grid-template-columns: repeat(auto-fit, minmax(7rem, 1fr)); gap: 1rem; margin: 0; padding: 1rem; background: var(--panel); border: 1px solid var(--linea); border-radius: var(--radio); }
    dt { color: var(--tinta-suave); }
    dd { margin: 0; font-size: 1.5rem; font-weight: 700; }
  `,
})
export class AlertaFicha {
  readonly id = input.required<string>();

  private readonly http = inject(HttpClient);
  private readonly movimientos = viewChild(MovimientosStock);
  protected readonly causas = CAUSAS;
  protected readonly opciones = Object.entries(CAUSAS);
  protected readonly alerta = signal<Alerta | null>(null);
  protected readonly causa = signal<CausaAlerta | ''>('');
  protected readonly nota = signal('');
  protected readonly ajuste = signal<number | null>(null);
  protected readonly guardando = signal(false);
  protected readonly error = signal('');
  protected readonly errorForm = signal('');
  /** Se mantiene al reintentar, para no ajustar dos veces. */
  private clave = '';
  private pedido?: Subscription;

  constructor() {
    // El aviso en vivo puede llevar de una alerta a otra sin salir de esta pantalla
    effect(() => {
      this.id();
      untracked(() => this.empezar());
    });
    const tiempoReal = inject(TiempoReal);
    merge(tiempoReal.escuchar('/topic/admin/alertas'), tiempoReal.escuchar('/topic/admin/stock'))
      .pipe(auditTime(300), takeUntilDestroyed())
      .subscribe(() => this.cargar());
  }

  private empezar(): void {
    this.clave = nuevaClave();
    this.alerta.set(null);
    this.causa.set('');
    this.nota.set('');
    this.ajuste.set(null);
    this.errorForm.set('');
    this.cargar();
  }

  private cargar(): void {
    this.pedido?.unsubscribe();
    this.pedido = this.http.get<Alerta>(`/api/alertas/${this.id()}`).subscribe({
      next: (a) => {
        this.alerta.set(a);
        this.error.set('');
      },
      error: (e) => this.error.set(mensajeError(e)),
    });
    this.movimientos()?.cargar();
  }

  protected resolver(a: Alerta): void {
    if (this.guardando()) return;
    const ajuste = this.ajuste();
    const problema = !this.causa()
      ? 'Elegí la causa'
      : ajuste !== null && (!Number.isInteger(ajuste) || !ajuste)
        ? 'El ajuste tiene que ser un número entero distinto de cero, o quedar vacío'
        : '';
    this.errorForm.set(problema);
    if (problema) return;

    this.guardando.set(true);
    this.http
      .post<Alerta>(
        `/api/alertas/${a.id}/resolver`,
        { causa: this.causa(), nota: this.nota().trim() || null, ajuste },
        { headers: { 'Idempotency-Key': this.clave } },
      )
      .subscribe({
        next: () => {
          this.guardando.set(false);
          this.cargar();
        },
        error: (e) => {
          this.guardando.set(false);
          this.errorForm.set(mensajeError(e));
        },
      });
  }
}
