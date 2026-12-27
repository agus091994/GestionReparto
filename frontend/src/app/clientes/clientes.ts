import { HttpClient } from '@angular/common/http';
import { Component, computed, inject, signal, viewChild } from '@angular/core';
import { toObservable, takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { catchError, debounceTime, EMPTY, switchMap, tap } from 'rxjs';

import { Saldo } from '../compartido/saldo';
import { mensajeError } from '../core/errores';
import { Cliente, Pagina, Usuario } from '../core/modelos';
import { Sesion } from '../core/sesion';
import { TransferirDialogo } from '../transferencias/transferir-dialogo';

@Component({
  selector: 'app-clientes',
  imports: [FormsModule, RouterLink, Saldo, TransferirDialogo],
  template: `
    <div class="cabecera">
      <h1>{{ sesion.esAdmin() ? 'Clientes' : 'Mis clientes' }}</h1>
      <div class="acciones">
        <a class="boton" routerLink="/clientes/nuevo">Nuevo cliente</a>
        @if (sesion.esAdmin() && !inactivos()) {
          <button type="button" class="boton secundario" (click)="eligiendo() ? terminar() : eligiendo.set(true)">
            {{ eligiendo() ? 'Dejar de elegir' : 'Transferir varios' }}
          </button>
        }
      </div>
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
              <option [value]="v.id">{{ v.nombre }}{{ v.activo ? '' : ' (inactivo)' }}</option>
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

    @if (eligiendo()) {
      <div class="barra">
        <label class="check">
          <input type="checkbox" [checked]="todosElegidos()" (change)="elegirTodos(!todosElegidos())" />
          Todos los de la lista
        </label>
        <button type="button" class="boton" [disabled]="!elegidos().size" (click)="transferir().abrir([...elegidos().values()])">
          Transferir{{ elegidos().size ? ' (' + elegidos().size + ')' : '' }}
        </button>
      </div>
    }

    @if (clientes().length) {
      <ul class="lista">
        @for (c of clientes(); track c.id) {
          <li>
            @if (eligiendo()) {
              <input
                type="checkbox"
                [attr.aria-label]="'Elegir a ' + c.nombre"
                [checked]="elegidos().has(c.id)"
                (change)="elegir(c)"
              />
            }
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
    <app-transferir-dialogo (transferido)="alTransferir()" />
  `,
  styles: `
    :host { display: grid; gap: 1.25rem; }
    .filtros { display: flex; flex-wrap: wrap; align-items: end; gap: .75rem 1rem; }
    .filtros .campo { flex: 1 1 14rem; }
    .barra { position: sticky; top: var(--alto-cabecera); display: flex; justify-content: space-between; align-items: center; gap: 1rem; padding: .5rem 1rem; background: var(--primario-suave); border-radius: var(--radio); }
    li { display: flex; align-items: center; }
    li > input { flex: none; width: 1.5rem; height: 1.5rem; margin: 0 0 0 1rem; accent-color: var(--primario); }
    li a { flex: 1; min-width: 0; display: flex; justify-content: space-between; align-items: center; gap: 1rem; padding: .9rem 1rem; color: inherit; text-decoration: none; }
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
  protected readonly vendedores = signal<Usuario[]>([]);
  protected readonly transferir = viewChild.required(TransferirDialogo);
  protected readonly eligiendo = signal(false);
  /** Se conserva al buscar, para juntar clientes de varias búsquedas. */
  protected readonly elegidos = signal(new Map<number, Cliente>());
  protected readonly todosElegidos = computed(
    () => !!this.clientes().length && this.clientes().every((c) => this.elegidos().has(c.id)),
  );
  private readonly version = signal(0);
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
    version: this.version(),
  }));

  constructor() {
    toObservable(this.consulta)
      .pipe(
        tap(() => this.cargando.set(true)),
        debounceTime(250),
        switchMap(({ version: _, ...params }) =>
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
      // Con los inactivos: justamente de ellos suele haber que pasar los clientes
      this.http.get<Usuario[]>('/api/usuarios').subscribe({
        next: (u) => this.vendedores.set(u.filter((v) => v.rol === 'VENDEDOR')),
        error: (e) => this.error.set(mensajeError(e)),
      });
    }
  }

  protected filtrar<T>(filtro: { set(valor: T): void }, valor: T): void {
    filtro.set(valor);
    this.pagina.set(0);
    if (this.inactivos()) this.terminar();
  }

  protected elegir(c: Cliente): void {
    this.elegidos.update((previos) => {
      const nuevos = new Map(previos);
      if (!nuevos.delete(c.id)) nuevos.set(c.id, c);
      return nuevos;
    });
  }

  protected elegirTodos(si: boolean): void {
    this.elegidos.update((previos) => {
      const nuevos = new Map(previos);
      for (const c of this.clientes()) {
        if (si) nuevos.set(c.id, c);
        else nuevos.delete(c.id);
      }
      return nuevos;
    });
  }

  protected terminar(): void {
    this.eligiendo.set(false);
    this.elegidos.set(new Map());
  }

  protected alTransferir(): void {
    this.terminar();
    this.pagina.set(0);
    this.version.update((v) => v + 1);
  }

  protected verMas(): void {
    this.pagina.update((p) => p + 1);
  }
}
