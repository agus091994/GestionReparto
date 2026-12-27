import { Component, inject } from '@angular/core';
import { RouterLink } from '@angular/router';

import { Sesion } from '../core/sesion';

@Component({
  selector: 'app-inicio',
  imports: [RouterLink],
  template: `
    <h1>Hola, {{ sesion.usuario()?.nombre }}</h1>
    @if (sesion.esAdmin()) {
      <p>Empezá cargando a tus vendedores en <a routerLink="/usuarios">Usuarios</a>.</p>
    } @else {
      <p>Armá <a routerLink="/ruta">tu ruta de hoy</a>, mirá los <a routerLink="/pedidos">pedidos pendientes</a> o elegí un cliente en <a routerLink="/clientes">Mis clientes</a> para venderle.</p>
    }
  `,
  styles: `:host { display: grid; gap: .5rem; } a { color: var(--primario); }`,
})
export class Inicio {
  protected readonly sesion = inject(Sesion);
}
