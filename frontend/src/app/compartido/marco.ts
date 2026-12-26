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
      <nav aria-label="Principal">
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
      <button type="button" (click)="salir()">Salir</button>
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
    @media (max-width: 40rem) {
      header { flex-wrap: wrap; justify-content: space-between; gap: 0; padding: 0 .25rem; }
      strong { padding-left: .75rem; }
      nav { order: 3; flex: 1 0 100%; }
    }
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
    main { width: min(100%, 60rem); margin: auto; padding: 1.25rem 1rem 3rem; }
  `,
})
export class Marco {
  private readonly sesion = inject(Sesion);
  private readonly router = inject(Router);

  protected readonly error = signal('');
  protected readonly enlaces = computed(() => [
    { ruta: '/', texto: 'Inicio' },
    { ruta: '/clientes', texto: this.sesion.esAdmin() ? 'Clientes' : 'Mis clientes' },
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
