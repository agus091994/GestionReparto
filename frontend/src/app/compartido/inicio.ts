import { DatePipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Component, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';

import { mensajeError } from '../core/errores';
import { Ruta } from '../core/modelos';
import { Sesion } from '../core/sesion';
import { ControlDelDia } from '../cuenta/control-dia';

/** Entrada del vendedor: a quién le toca visitar hoy y cuánto lleva vendido. La del administrador es el panel. */
@Component({
  selector: 'app-inicio',
  imports: [ControlDelDia, DatePipe, RouterLink],
  template: `
    <h1>Hola, {{ sesion.usuario()?.nombre }}</h1>
    @if (error()) {
      <p class="aviso-error" role="alert">{{ error() }}</p>
    }
    @if (ruta(); as r) {
      @if (r.atrasadas.length) {
        <p class="aviso">
          Te faltó visitar a
          @for (a of r.atrasadas; track a.clienteId) {
            <strong>{{ a.cliente }}</strong> ({{ a.fecha | date: 'EEEE dd/MM' }}){{ $last ? '.' : ', ' }}
          }
          <a routerLink="/ruta">Pasarlos a otro día o eliminarlos</a>
        </p>
      }
      <app-control-dia />
      <div class="cabecera">
        <h2>Hoy {{ r.fecha | date: 'EEEE dd/MM' }}: {{ faltan().length === 1 ? 'te falta visitar 1 cliente' : 'te falta visitar ' + faltan().length + ' clientes' }}</h2>
        <a class="boton" routerLink="/ruta">Ir a mi ruta</a>
      </div>
      <ul class="lista enlaces">
        @for (p of faltan(); track p.clienteId) {
          <li>
            <a [routerLink]="['/clientes', p.clienteId]">
              <span class="datos"><strong>{{ p.cliente }}</strong><span class="suave">{{ p.direccion }}</span></span>
              @if (p.pedidos.length) {
                <span class="pildora amarilla">Tiene pedido</span>
              }
            </a>
          </li>
        } @empty {
          <li class="vacio suave">
            {{ r.paradas.length ? 'Ya visitaste a todos los de hoy.' : 'No tenés clientes para hoy.' }}
          </li>
        }
      </ul>
      <p>
        Elegí qué días visitás a cada uno en <a routerLink="/dias-visita">Días de visita</a>.
        @if (r.disponibles.length) {
          Hay <a routerLink="/ruta">otros clientes con pedidos para entregar</a>.
        }
      </p>
    } @else if (!error()) {
      <p class="suave">Cargando…</p>
    }
  `,
  styles: `
    :host { display: grid; gap: 1rem; }
    p a { color: var(--primario); }
    .vacio { padding: .8rem 1rem; }
  `,
})
export class Inicio {
  protected readonly sesion = inject(Sesion);
  protected readonly ruta = signal<Ruta | null>(null);
  protected readonly error = signal('');
  protected readonly faltan = computed(() => this.ruta()?.paradas.filter((p) => !p.visitado) ?? []);

  constructor() {
    inject(HttpClient)
      .get<Ruta>('/api/rutas')
      .subscribe({ next: (r) => this.ruta.set(r), error: (e) => this.error.set(mensajeError(e)) });
  }
}
