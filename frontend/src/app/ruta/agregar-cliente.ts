import { HttpClient } from '@angular/common/http';
import { Component, computed, inject, input, output, signal } from '@angular/core';
import { takeUntilDestroyed, toObservable } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { catchError, debounceTime, of, switchMap } from 'rxjs';

import { Cliente, Pagina } from '../core/modelos';

/** Busca entre todos los clientes propios para sumar uno que ese día no toca. */
@Component({
  selector: 'app-agregar-cliente',
  imports: [FormsModule],
  template: `
    <label class="campo">
      Agregar otro cliente
      <input type="search" placeholder="Buscá por nombre, dirección o teléfono" [(ngModel)]="buscar" />
    </label>
    @if (buscar().trim()) {
      <ul class="lista">
        @for (c of visibles(); track c.id) {
          <li>
            <span class="datos"><strong>{{ c.nombre }}</strong><span class="suave">{{ c.direccion }}</span></span>
            <button type="button" class="boton secundario" [attr.aria-label]="'Sumar a ' + c.nombre" [disabled]="ocupado()" (click)="elegir(c)">Agregar</button>
          </li>
        } @empty {
          <li class="suave">{{ encontrados() ? 'Ningún otro cliente coincide.' : 'Buscando…' }}</li>
        }
      </ul>
    }
  `,
  styles: `
    :host { display: grid; gap: .6rem; }
    li { display: flex; justify-content: space-between; align-items: center; gap: .75rem; padding: .6rem 1rem; }
  `,
})
export class AgregarCliente {
  readonly enRuta = input.required<number[]>();
  readonly ocupado = input(false);
  readonly elegido = output<number>();
  protected readonly buscar = signal('');
  protected readonly encontrados = signal<Cliente[] | null>(null);
  protected readonly visibles = computed(() => (this.encontrados() ?? []).filter((c) => !this.enRuta().includes(c.id)).slice(0, 8));

  constructor() {
    const http = inject(HttpClient);
    toObservable(this.buscar)
      .pipe(
        debounceTime(250),
        switchMap((b) =>
          b.trim()
            ? http.get<Pagina<Cliente>>('/api/clientes', { params: { buscar: b.trim() } }).pipe(catchError(() => of({ items: [] as Cliente[] })))
            : of(null),
        ),
        takeUntilDestroyed(),
      )
      .subscribe((r) => this.encontrados.set(r?.items ?? null));
  }

  protected elegir(c: Cliente): void {
    this.buscar.set('');
    this.elegido.emit(c.id);
  }
}
