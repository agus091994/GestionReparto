import { Component, computed, inject, signal } from '@angular/core';
import { Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';

import { mensajeError } from '../core/errores';
import { Sesion } from '../core/sesion';

@Component({
  selector: 'app-marco',
  imports: [RouterOutlet, RouterLink, RouterLinkActive],
  template: `
    <header>
      <strong>Reparto</strong>
      <button type="button" class="menu" aria-controls="menu" [attr.aria-expanded]="abierto()" (click)="abierto.set(!abierto())">
        {{ abierto() ? 'Cerrar' : 'Menú' }}
      </button>
      <nav id="menu" aria-label="Principal" [class.abierto]="abierto()" (click)="abierto.set(false)">
        @for (e of enlaces(); track e.ruta) {
          <a
            [routerLink]="e.ruta"
            routerLinkActive="activo"
            ariaCurrentWhenActive="page"
            [routerLinkActiveOptions]="{ exact: e.ruta === '/' }"
            >{{ e.texto }}</a
          >
        }
      </nav>
      <button type="button" class="salir" (click)="salir()">Salir</button>
    </header>
    @if (error()) {
      <p class="aviso-error" role="alert">{{ error() }}</p>
    }
    <main><router-outlet /></main>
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
      strong { padding-left: .75rem; }
      .menu { display: inline-flex; margin-left: auto; }
      nav { display: none; order: 3; flex: 1 0 100%; flex-direction: column; padding-bottom: .5rem; }
      nav.abierto { display: flex; }
      a.activo { box-shadow: inset 3px 0 #e8a33d; }
    }
    main { width: min(100%, 60rem); margin: auto; padding: 1.25rem 1rem 3rem; }
  `,
})
export class Marco {
  private readonly sesion = inject(Sesion);
  private readonly router = inject(Router);

  protected readonly error = signal('');
  protected readonly abierto = signal(false);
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
          { ruta: '/vehiculos', texto: 'Vehículos' },
          { ruta: '/usuarios', texto: 'Usuarios' },
        ]
      : []),
  ]);

  protected salir(): void {
    this.sesion.salir().subscribe({
      next: () => this.router.navigateByUrl('/login'),
      error: (e) => this.error.set(mensajeError(e)),
    });
  }
}
