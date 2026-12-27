import { CurrencyPipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Component, computed, inject, input, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { forkJoin, of } from 'rxjs';

import { Cantidades, ProductoElegible, SelectorProductos } from '../compartido/selector-productos';
import { Borradores } from '../core/borradores';
import { nuevaClave } from '../core/clave';
import { totalDe } from '../core/dinero';
import { mensajeError } from '../core/errores';
import { hoy } from '../core/fechas';
import { Cliente, Pedido, Producto } from '../core/modelos';

interface Borrador {
  clave: string;
  cantidades: Cantidades;
  fecha: string;
}

/** Pedido nuevo (?cliente=) o edición de uno pendiente (/pedidos/:id/editar). */
@Component({
  selector: 'app-pedido-form',
  imports: [CurrencyPipe, FormsModule, RouterLink, SelectorProductos],
  template: `
    <h1>{{ id() ? 'Editar pedido ' + id() : 'Nuevo pedido' }}</h1>
    @if (avisoBorrador()) {
      <p class="aviso">Quedó un pedido sin confirmar por un corte de conexión. Reintentá: si ya se había registrado, no se duplica.</p>
    }
    @if (nombreCliente()) {
      <p>Cliente: <strong>{{ nombreCliente() }}</strong></p>
      <form class="formulario" (ngSubmit)="guardar()">
        <label class="campo">
          Fecha de entrega
          <input type="date" name="fecha" [(ngModel)]="fecha" />
        </label>
        <app-selector-productos [productos]="productos()" [(cantidades)]="cantidades" />
        <p class="total">Total: <strong>{{ total() | currency: 'ARS' : 'symbol-narrow' }}</strong></p>
        @if (error()) {
          <p class="aviso-error" role="alert">{{ error() }}</p>
        }
        <div class="acciones">
          <button class="boton" [disabled]="guardando()">{{ guardando() ? 'Guardando…' : 'Guardar pedido' }}</button>
          <a class="boton secundario" [routerLink]="id() ? ['/pedidos', id()] : ['/clientes', cliente()]">Cancelar</a>
        </div>
      </form>
    } @else if (error()) {
      <p class="aviso-error" role="alert">{{ error() }}</p>
    } @else {
      <p class="suave">Cargando…</p>
    }
  `,
  styles: `:host { display: grid; gap: 1rem; max-width: 40rem; } .total { font-size: 1.25rem; }`,
})
export class PedidoForm implements OnInit {
  readonly id = input<string>();
  readonly cliente = input<string>();

  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);
  private readonly borradores = inject(Borradores);
  protected readonly nombreCliente = signal('');
  protected readonly productos = signal<ProductoElegible[]>([]);
  protected readonly cantidades = signal<Cantidades>({});
  protected readonly fecha = signal(hoy());
  protected readonly avisoBorrador = signal(false);
  protected readonly guardando = signal(false);
  protected readonly error = signal('');
  protected readonly total = computed(() =>
    totalDe(this.productos().map((p) => ({ precio: p.precio, cantidad: this.cantidades()[p.id] ?? 0 }))),
  );
  private clave = nuevaClave();

  ngOnInit(): void {
    forkJoin({
      pedido: this.id() ? this.http.get<Pedido>(`/api/pedidos/${this.id()}`) : of(null),
      cliente: this.id() ? of(null) : this.http.get<Cliente>(`/api/clientes/${this.cliente()}`),
      productos: this.http.get<Producto[]>('/api/productos'),
    }).subscribe({
      next: ({ pedido, cliente, productos }) => {
        this.productos.set(this.elegibles(productos, pedido));
        if (pedido) {
          this.fecha.set(pedido.fechaEntrega);
          this.cantidades.set(Object.fromEntries(pedido.items.map((i) => [i.productoId, i.cantidad])));
        } else {
          this.restaurar();
        }
        this.nombreCliente.set((pedido?.cliente ?? cliente?.nombre)!);
      },
      error: (e) => this.error.set(mensajeError(e)),
    });
  }

  protected guardar(): void {
    if (this.guardando()) return;
    const items = Object.entries(this.cantidades()).map(([id, cantidad]) => ({ productoId: +id, cantidad }));
    if (!items.length || !this.fecha()) {
      this.error.set('Elegí la fecha de entrega y al menos un producto');
      return;
    }
    const datos = { fechaEntrega: this.fecha(), items };
    if (!this.id()) {
      const borrador: Borrador = { clave: this.clave, cantidades: this.cantidades(), fecha: this.fecha() };
      this.borradores.guardar(this.nombreBorrador, borrador);
    }
    this.error.set('');
    this.guardando.set(true);
    (this.id()
      ? this.http.put<Pedido>(`/api/pedidos/${this.id()}`, datos)
      : this.http.post<Pedido>('/api/pedidos', { clienteId: +this.cliente()!, ...datos }, { headers: { 'Idempotency-Key': this.clave } })
    ).subscribe({
      next: (p) => {
        if (!this.id()) this.borradores.borrar(this.nombreBorrador);
        void this.router.navigate(['/pedidos', p.id], { replaceUrl: true, state: { compartir: !this.id() } });
      },
      error: (e) => {
        if (!this.id()) this.borradores.borrarSiFueRechazada(this.nombreBorrador, e);
        this.guardando.set(false);
        this.error.set(mensajeError(e));
      },
    });
  }

  /** Lo que ya está en el pedido conserva su precio, y sigue disponible aunque se haya desactivado. */
  private elegibles(productos: Producto[], pedido: Pedido | null): ProductoElegible[] {
    const acordados = new Map(pedido?.items.map((i) => [i.productoId, i]));
    const activos = productos.filter((p) => p.activo || acordados.has(p.id));
    const presentes = new Set(activos.map((p) => p.id));
    return [
      ...activos.map((p) => ({ ...p, precio: acordados.get(p.id)?.precio ?? p.precio, stock: null })),
      ...(pedido?.items ?? [])
        .filter((i) => !presentes.has(i.productoId))
        .map((i) => ({ id: i.productoId, nombre: i.producto, precio: i.precio, miniatura: null, stock: null })),
    ];
  }

  private restaurar(): void {
    const previo = this.borradores.leer<Borrador>(this.nombreBorrador);
    if (!previo) return;
    this.clave = previo.clave;
    this.cantidades.set(previo.cantidades);
    this.fecha.set(previo.fecha);
    this.avisoBorrador.set(true);
  }

  private get nombreBorrador(): string {
    return `pedido-${this.cliente()}`;
  }
}
