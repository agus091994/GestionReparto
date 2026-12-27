import { HttpClient } from '@angular/common/http';
import { signal } from '@angular/core';
import { Subscription } from 'rxjs';

import { mensajeError } from './errores';
import { Pagina } from './modelos';

export type Filtros = Record<string, string>;

/** Lista paginada con "Ver más". Un filtro nuevo descarta la respuesta del anterior. */
export class Listado<T extends { id: number }> {
  readonly items = signal<T[]>([]);
  readonly hayMas = signal(false);
  readonly cargando = signal(true);
  readonly error = signal('');
  private filtros: Filtros = {};
  private pagina = 0;
  private pedido?: Subscription;

  constructor(
    private readonly http: HttpClient,
    private readonly url: () => string,
  ) {}

  filtrar(filtros: Filtros = this.filtros): void {
    this.filtros = filtros;
    this.traer(0);
  }

  verMas(): void {
    this.traer(this.pagina + 1);
  }

  private traer(pagina: number): void {
    this.pedido?.unsubscribe();
    this.cargando.set(true);
    this.pedido = this.http.get<Pagina<T>>(this.url(), { params: { ...this.filtros, pagina } }).subscribe({
      next: (r) => {
        this.pagina = pagina;
        this.items.update((previos) => {
          if (!pagina) return r.items;
          // Si entró uno nuevo, la página siguiente repite alguno ya mostrado
          const vistos = new Set(previos.map((i) => i.id));
          return [...previos, ...r.items.filter((i) => !vistos.has(i.id))];
        });
        this.hayMas.set(r.hayMas);
        this.error.set('');
        this.cargando.set(false);
      },
      error: (e) => {
        this.error.set(mensajeError(e));
        this.cargando.set(false);
      },
    });
  }
}
