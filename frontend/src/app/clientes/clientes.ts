import { HttpClient } from '@angular/common/http';
import { Component, computed, inject, signal } from '@angular/core';
import { toObservable, takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { catchError, debounceTime, EMPTY, switchMap, tap } from 'rxjs';

import { Saldo } from '../compartido/saldo';
import { mensajeError } from '../core/errores';
import { Cliente, Pagina, Vendedor } from '../core/modelos';
import { Sesion } from '../core/sesion';

@Component({
  selector: 'app-clientes',
  imports: [FormsModule, RouterLink, Saldo],
  template: `
    <div class="cabecera">
      <h1>{{ sesion.esAdmin() ? 'Clientes' : 'Mis clientes' }}</h1>
      <a class="boton" routerLink="/clientes/nuevo">Nuevo cliente</a>
    </div>

    <div class="filtros">
      <label class="campo">
        Buscar
        <input
          type="search"
          placeholder="Nombre, dirección o teléfono"
          [ngModel]="buscar()"
          (ngModelChange)="filtrar(buscar, $event)"
        />
      </label>
      @if (sesion.esAdmin()) {
        <label class="campo">
          Vendedor
          <select [ngModel]="vendedor()" (ngModelChange)="filtrar(vendedor, $event)">
            <option value="">Todos</option>
            @for (v of vendedores(); track v.id) {
              <option [value]="v.id">{{ v.nombre }}</option>
            }
          </select>
        </label>
      }
      <label class="check">
        <input type="checkbox" [ngModel]="conDeuda()" (ngModelChange)="filtrar(conDeuda, $event)" />
        Con deuda
      </label>
      @if (sesion.esAdmin()) {
        <label class="check">
          <input type="checkbox" [ngModel]="inactivos()" (ngModelChange)="filtrar(inactivos, $event)" />
          Dados de baja
        </label>
      }
    </div>

    @if (error()) {
      <p class="aviso-error" role="alert">{{ error() }}</p>
    }

    @if (clientes().length) {
      <ul class="lista">
        @for (c of clientes(); track c.id) {
          <li>
            <a [routerLink]="['/clientes', c.id]">
              <span class="datos">
                <strong>{{ c.nombre }}</strong>
                <span class="suave">{{ c.direccion }}</span>
                @if (sesion.esAdmin()) {
                  <span class="suave">Vendedor: {{ c.vendedor }}</span>
                }
              </span>
              <app-saldo [valor]="c.saldo" />
            </a>
          </li>
        }
      </ul>
    } @else if (!cargando() && !error()) {
      <p class="suave">
        {{ hayFiltros() ? 'Ningún cliente coincide con la búsqueda.' : 'Todavía no hay clientes. Cargá el primero con "Nuevo cliente".' }}
      </p>
    }
    @if (cargando()) {
      <p class="suave">Cargando…</p>
    } @else if (hayMas()) {
      <button type="button" class="boton secundario" (click)="verMas()">Ver más</button>
    }
  `,
  styles: `
    :host { display: grid; gap: 1.25rem; }
    .filtros { display: flex; flex-wrap: wrap; align-items: end; gap: .75rem 1rem; }
    .filtros .campo { flex: 1 1 14rem; }
    li a { display: flex; justify-content: space-between; align-items: center; gap: 1rem; padding: .9rem 1rem; color: inherit; text-decoration: none; }
    li a:hover { background: var(--primario-suave); }
    .datos { display: grid; min-width: 0; overflow-wrap: anywhere; }
    app-saldo { text-align: right; }
  `,
})
export class Clientes {
  private readonly http = inject(HttpClient);
  protected readonly sesion = inject(Sesion);

  protected readonly buscar = signal('');
  protected readonly vendedor = signal('');
  protected readonly conDeuda = signal(false);
  protected readonly inactivos = signal(false);
  private readonly pagina = signal(0);

  protected readonly clientes = signal<Cliente[]>([]);
  protected readonly vendedores = signal<Vendedor[]>([]);
  protected readonly hayMas = signal(false);
  protected readonly cargando = signal(true);
  protected readonly error = signal('');
  protected readonly hayFiltros = computed(
    () => !!this.buscar().trim() || !!this.vendedor() || this.conDeuda() || this.inactivos(),
  );

  private readonly consulta = computed(() => ({
    buscar: this.buscar().trim(),
    conDeuda: this.conDeuda(),
    inactivos: this.inactivos(),
    ...(this.vendedor() ? { vendedor: this.vendedor() } : {}),
    pagina: this.pagina(),
  }));

  constructor() {
    toObservable(this.consulta)
      .pipe(
        tap(() => this.cargando.set(true)),
        debounceTime(250),
        switchMap((params) =>
          this.http.get<Pagina<Cliente>>('/api/clientes', { params }).pipe(
            tap((r) => {
              this.clientes.update((previos) => (params.pagina ? [...previos, ...r.items] : r.items));
              this.hayMas.set(r.hayMas);
              this.error.set('');
              this.cargando.set(false);
            }),
            catchError((e) => {
              this.error.set(mensajeError(e));
              this.cargando.set(false);
              return EMPTY;
            }),
          ),
        ),
        takeUntilDestroyed(),
      )
      .subscribe();
    if (this.sesion.esAdmin()) {
      this.http.get<Vendedor[]>('/api/vendedores').subscribe({
        next: (v) => this.vendedores.set(v),
        error: (e) => this.error.set(mensajeError(e)),
      });
    }
  }

  protected filtrar<T>(filtro: { set(valor: T): void }, valor: T): void {
    filtro.set(valor);
    this.pagina.set(0);
  }

  protected verMas(): void {
    this.pagina.update((p) => p + 1);
  }
}
