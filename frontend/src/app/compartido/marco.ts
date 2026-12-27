import { HttpClient } from '@angular/common/http';
import { Component, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';

import { mensajeError } from '../core/errores';
import { AlertasCambio } from '../core/modelos';
import { Sesion } from '../core/sesion';
import { TiempoReal } from '../core/tiempo-real';

@Component({
  selector: 'app-marco',
  imports: [RouterOutlet, RouterLink, RouterLinkActive],
  template: `
    <header>
      <strong>Reparto</strong>
      <button type="button" class="menu" aria-controls="menu" [attr.aria-expanded]="abierto()" (click)="abierto.set(!abierto())">
        {{ abierto() ? 'Cerrar' : 'Menú' }}
        @if (pendientes() && !abierto()) {
          <span class="cuenta">{{ pendientes() }}<span class="oculto"> alertas pendientes</span></span>
        }
      </button>
      <nav id="menu" aria-label="Principal" [class.abierto]="abierto()" (click)="abierto.set(false)">
        @for (e of enlaces(); track e.ruta) {
          <a
            [routerLink]="e.ruta"
            routerLinkActive="activo"
            ariaCurrentWhenActive="page"
            [routerLinkActiveOptions]="{ exact: e.ruta === '/' }"
            >{{ e.texto }}
            @if (e.ruta === '/alertas' && pendientes()) {
              <span class="cuenta">{{ pendientes() }}<span class="oculto"> pendientes</span></span>
            }
          </a>
        }
      </nav>
      <button type="button" class="salir" (click)="salir()">Salir</button>
    </header>
    @if (error()) {
      <p class="aviso-error" role="alert">{{ error() }}</p>
    }
    <main><router-outlet /></main>
    <div class="avisos" role="status">
      @if (nueva(); as n) {
        <div class="nueva">
          <a [routerLink]="['/alertas', n.id]" (click)="nueva.set(null)">
            <span>
              <strong>Venta fuera de stock</strong><br />
              {{ n.vendedor }} vendió {{ n.cantidad }} de {{ n.producto }} y figuraban {{ n.stock }}
            </span>
          </a>
          <button type="button" (click)="nueva.set(null)">Cerrar</button>
        </div>
      }
    </div>
  `,
  styles: `
    header {
      position: sticky;
      top: 0;
      z-index: 1;
      display: flex;
      align-items: center;
      gap: 1rem;
      padding: .25rem 1rem;
      background: var(--primario);
      color: #fff;
    }
    nav { display: flex; flex: 1; gap: .25rem; overflow-x: auto; white-space: nowrap; }
    a, button {
      display: inline-flex;
      align-items: center;
      min-height: 48px;
      padding: 0 .75rem;
      border: 0;
      background: none;
      color: inherit;
      font: inherit;
      text-decoration: none;
      cursor: pointer;
    }
    a.activo { font-weight: 700; box-shadow: inset 0 -3px #e8a33d; }
    .menu { display: none; }
    @media (max-width: 62rem) {
      header { flex-wrap: wrap; gap: 0; padding: 0 .25rem; }
      header > strong { padding-left: .75rem; }
      .menu { display: inline-flex; margin-left: auto; }
      nav { display: none; order: 3; flex: 1 0 100%; flex-direction: column; padding-bottom: .5rem; }
      nav.abierto { display: flex; }
      a.activo { box-shadow: inset 3px 0 #e8a33d; }
    }
    .cuenta { margin-left: .4rem; padding: 0 .5rem; border-radius: 1rem; background: #e8a33d; color: var(--tinta); font-size: .85rem; font-weight: 700; }
    .oculto { position: absolute; width: 1px; height: 1px; overflow: hidden; clip-path: inset(50%); }
    .avisos { position: fixed; z-index: 2; inset: auto 1rem 1rem; display: grid; justify-items: center; pointer-events: none; }
    .nueva { display: flex; width: min(100%, 32rem); border-radius: var(--radio); background: var(--tinta); color: #fff; box-shadow: 0 4px 16px rgb(20 39 46 / .35); pointer-events: auto; }
    .nueva a { flex: 1; min-width: 0; padding-block: .75rem; overflow-wrap: anywhere; }
    .nueva button { text-decoration: underline; }
    main { width: min(100%, 60rem); margin: auto; padding: 1.25rem 1rem 3rem; }
  `,
})
export class Marco {
  private readonly sesion = inject(Sesion);
  private readonly router = inject(Router);
  private readonly http = inject(HttpClient);

  protected readonly error = signal('');
  protected readonly abierto = signal(false);
  protected readonly pendientes = signal(0);
  protected readonly nueva = signal<AlertasCambio['nuevas'][number] | null>(null);
  protected readonly enlaces = computed(() => [
    { ruta: '/', texto: 'Inicio' },
    { ruta: '/clientes', texto: this.sesion.esAdmin() ? 'Clientes' : 'Mis clientes' },
    { ruta: '/pedidos', texto: 'Pedidos' },
    { ruta: '/ventas', texto: 'Ventas' },
    { ruta: '/cobros', texto: 'Cobros' },
    { ruta: '/deudores', texto: 'Deudores' },
    { ruta: '/productos', texto: 'Productos' },
    ...(this.sesion.esAdmin() 
      ? [
          { ruta: '/alertas', texto: 'Alertas' },
          { ruta: '/vehiculos', texto: 'Vehículos' },
          { ruta: '/usuarios', texto: 'Usuarios' },
        ]
      : []),
  ]);

  constructor() {
    if (this.sesion.esAdmin()) {
      // Pide la cantidad también al abrir, por si el canal en vivo no conecta
      this.contarPendientes();
      inject(TiempoReal)
        .escuchar<AlertasCambio>('/topic/admin/alertas')
        .pipe(takeUntilDestroyed())
        .subscribe((cambio) => {
          if (cambio?.nuevas.length) this.nueva.set(cambio.nuevas[0]);
          this.contarPendientes();
        });
    }
  }

  private contarPendientes(): void {
    this.http.get<{ cantidad: number }>('/api/alertas/pendientes').subscribe({
      next: (r) => this.pendientes.set(r.cantidad),
      error: () => undefined,
    });
  }

  protected salir(): void {
    this.sesion.salir().subscribe({
      next: () => this.router.navigateByUrl('/login'),
      error: (e) => this.error.set(mensajeError(e)),
    });
  }
}
