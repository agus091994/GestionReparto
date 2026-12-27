import { CurrencyPipe } from '@angular/common';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Component, computed, inject, input, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { forkJoin, map, Observable, of, switchMap } from 'rxjs';

import { Renglones } from '../compartido/renglones';
import { Saldo } from '../compartido/saldo';
import { Cantidades, ProductoElegible, SelectorProductos } from '../compartido/selector-productos';
import { Borradores } from '../core/borradores';
import { nuevaClave } from '../core/clave';
import { aCobrar, sumar, tieneCentavosValidos, totalDe } from '../core/dinero';
import { mensajeError } from '../core/errores';
import { Boleta, Cliente, Faltante, MedioPago, MiStock, Pedido, Producto } from '../core/modelos';
import { Coordenadas, ubicacionActual } from '../core/ubicacion';
import { SelectorMedio } from '../cuenta/medio-pago';

interface Borrador {
  clave: string;
  cantidades: Cantidades;
  incluirDeuda: boolean;
  pagado: number;
  medio?: MedioPago | null;
  confirmar: boolean;
  motivo: string;
}

/** Venta directa (?cliente=) o entrega de un pedido (?pedido=). */
@Component({
  selector: 'app-venta-form',
  imports: [CurrencyPipe, FormsModule, RouterLink, Renglones, Saldo, SelectorMedio, SelectorProductos],
  template: `
    <h1>{{ pedido() ? 'Entregar pedido ' + pedido() : 'Nueva venta' }}</h1>
    @if (avisoBorrador()) {
      <p class="aviso">
        Quedó una venta sin confirmar por un corte de conexión. Revisala y reintentá: si ya se había registrado, no se duplica.
      </p>
    }
    @if (datosCliente(); as c) {
      <p>
        <a [routerLink]="['/clientes', c.id]">{{ c.nombre }}</a>
        <br /><app-saldo [valor]="c.saldo" />
      </p>
      @if (sinVehiculo()) {
        <p class="aviso-error" role="alert">No tenés un vehículo asignado. Pedíselo al administrador para poder vender.</p>
      }
      <form class="formulario" (ngSubmit)="guardar()">
        @if (datosPedido(); as p) {
          <app-renglones [items]="p.items" [total]="total()" />
          <a [routerLink]="['/pedidos', p.id, 'editar']">Cambiar los productos del pedido</a>
        } @else {
          <app-selector-productos [productos]="productos()" [cantidades]="cantidades()" (cantidadesChange)="elegir($event)" />
        }

        <section class="cobro">
          @if (!datosPedido()) {
            <p class="fila"><span>Total de la venta</span><strong>{{ total() | currency: 'ARS' : 'symbol-narrow' }}</strong></p>
          }
          @if (c.saldo > 0) {
            <label class="check">
              <input type="checkbox" name="deuda" [(ngModel)]="incluirDeuda" />
              Sumar la deuda anterior de {{ c.saldo | currency: 'ARS' : 'symbol-narrow' }}
            </label>
          } @else if (c.saldo < 0) {
            <p class="fila"><span>Saldo a favor</span><span class="a-favor">−{{ -c.saldo | currency: 'ARS' : 'symbol-narrow' }}</span></p>
          }
          <p class="fila grande"><span>Total a cobrar</span><strong>{{ cobrar() | currency: 'ARS' : 'symbol-narrow' }}</strong></p>
          <label class="campo">
            Monto pagado
            <input type="number" name="pagado" inputmode="decimal" min="0" step="0.01" [(ngModel)]="pagado" />
          </label>
          <div class="acciones">
            <button type="button" class="boton secundario" (click)="pagado.set(cobrar())">Pagó todo</button>
            <button type="button" class="boton secundario" (click)="pagado.set(0)">No pagó</button>
          </div>
          @if (pagado()) {
            <app-medio-pago [(medio)]="medio" />
          }
          @if (pagado() !== null) {
            <p class="fila"><span>Cómo queda la cuenta</span><app-saldo [valor]="restante()" /></p>
          }
        </section>

        @if (faltantes().length) {
          <section class="aviso" role="alert">
            <strong>No hay stock suficiente en tu vehículo</strong>
            @for (f of faltantes(); track f.productoId) {
              <span>{{ f.producto }}: figuran {{ f.stock }} y vendés {{ f.cantidad }}</span>
            }
            <label class="campo">
              Motivo (opcional)
              <input name="motivo" maxlength="300" autocomplete="off" [(ngModel)]="motivo" />
            </label>
            <span>Si seguís, la venta queda marcada fuera de stock.</span>
          </section>
        }
        @if (error()) {
          <p class="aviso-error" role="alert">{{ error() }}</p>
        }
        <div class="acciones">
          <button class="boton" [disabled]="guardando() || sinVehiculo()">
            {{ guardando() ? 'Guardando…' : faltantes().length ? 'Vender igual' : 'Confirmar venta' }}
          </button>
          <a class="boton secundario" [routerLink]="datosPedido() ? ['/pedidos', datosPedido()!.id] : ['/clientes', c.id]">Cancelar</a>
        </div>
      </form>
    } @else if (error()) {
      <p class="aviso-error" role="alert">{{ error() }}</p>
    } @else {
      <p class="suave">Cargando…</p>
    }
  `,
  styles: `
    :host { display: grid; gap: 1rem; max-width: 40rem; }
    .cobro { display: grid; gap: .75rem; padding: 1rem; background: var(--panel); border: 1px solid var(--linea); border-radius: var(--radio); }
    .fila { display: flex; justify-content: space-between; align-items: baseline; gap: 1rem; }
    .grande { font-size: 1.25rem; }
    .aviso { display: grid; gap: .5rem; }
    a:not(.boton) { color: var(--primario); }
  `,
})
export class VentaForm implements OnInit {
  readonly cliente = input<string>();
  readonly pedido = input<string>();

  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);
  private readonly borradores = inject(Borradores);

  protected readonly datosCliente = signal<Cliente | null>(null);
  protected readonly datosPedido = signal<Pedido | null>(null);
  protected readonly productos = signal<ProductoElegible[]>([]);
  protected readonly sinVehiculo = signal(false);
  protected readonly cantidades = signal<Cantidades>({});
  protected readonly incluirDeuda = signal(false);
  protected readonly pagado = signal<number | null>(null);
  protected readonly medio = signal<MedioPago | null>(null);
  protected readonly motivo = signal('');
  protected readonly faltantes = signal<Faltante[]>([]);
  protected readonly avisoBorrador = signal(false);
  protected readonly guardando = signal(false);
  protected readonly error = signal('');

  protected readonly total = computed(() =>
    totalDe(
      this.datosPedido()?.items ??
        this.productos().map((p) => ({ precio: p.precio, cantidad: this.cantidades()[p.id] ?? 0 })),
    ),
  );
  protected readonly cobrar = computed(() =>
    aCobrar(this.total(), this.datosCliente()?.saldo ?? 0, this.incluirDeuda()),
  );
  protected readonly restante = computed(() =>
    sumar(this.datosCliente()?.saldo ?? 0, this.total(), -(this.pagado() ?? 0)),
  );

  private clave = nuevaClave();
  private ubicacion: Coordenadas = { latitud: null, longitud: null };

  private get nombreBorrador(): string {
    return this.pedido() ? `entrega-${this.pedido()}` : `venta-${this.cliente()}`;
  }

  ngOnInit(): void {
    void ubicacionActual().then((u) => (this.ubicacion = u));
    const previo = this.borradores.leer<Borrador>(this.nombreBorrador);
    this.cargar().subscribe({
      next: () => {
        if (this.datosPedido()?.ventaId) {
          // El intento anterior sí había llegado: se muestra su boleta
          this.terminar(this.datosPedido()!.ventaId!);
        } else if (previo) {
          this.restaurar(previo);
        }
      },
      error: (e) => this.error.set(mensajeError(e)),
    });
  }

  /** Si cambia lo que se vende, la confirmación de falta de stock deja de valer. */
  protected elegir(cantidades: Cantidades): void {
    this.cantidades.set(cantidades);
    this.faltantes.set([]);
  }

  protected guardar(): void {
    if (this.guardando()) return;
    const pagado = this.pagado();
    const items = Object.entries(this.cantidades()).map(([id, cantidad]) => ({ productoId: +id, cantidad }));
    if (!this.datosPedido() && !items.length) {
      this.error.set('Elegí al menos un producto');
      return;
    }
    if (pagado === null || pagado < 0 || !tieneCentavosValidos(pagado)) {
      this.error.set('Indicá cuánto pagó. Si no pagó nada, poné 0');
      return;
    }
    const medio = pagado ? this.medio() : null;
    if (pagado && !medio) {
      this.error.set('Indicá si pagó en efectivo o electrónico');
      return;
    }
    const confirmar = this.faltantes().length > 0;
    const cobro = {
      total: this.total(),
      incluirDeuda: this.incluirDeuda(),
      pagado,
      medio,
      confirmarSinStock: confirmar,
      motivoSinStock: confirmar ? this.motivo().trim() || null : null,
      ...this.ubicacion,
    };
    const borrador: Borrador = {
      clave: this.clave,
      cantidades: this.cantidades(),
      incluirDeuda: this.incluirDeuda(),
      pagado,
      medio,
      confirmar,
      motivo: this.motivo(),
    };
    this.borradores.guardar(this.nombreBorrador, borrador);
    this.error.set('');
    this.guardando.set(true);
    const headers = { 'Idempotency-Key': this.clave };
    (this.datosPedido()
      ? this.http.post<Boleta>(`/api/pedidos/${this.datosPedido()!.id}/entregar`, cobro, { headers })
      : this.http.post<Boleta>('/api/ventas', { clienteId: this.datosCliente()!.id, items, cobro }, { headers })
    ).subscribe({ next: (b) => this.terminar(b.id), error: (e: HttpErrorResponse) => this.fallo(e) });
  }

  private fallo(e: HttpErrorResponse): void {
    this.guardando.set(false);
    this.borradores.borrarSiFueRechazada(this.nombreBorrador, e);
    if (e.error?.codigo === 'SIN_STOCK') {
      this.faltantes.set(e.error.faltantes);
      return;
    }
    this.error.set(mensajeError(e));
    if (e.error?.codigo === 'TOTAL_CAMBIO') {
      this.cargar().subscribe({ error: (otro) => this.error.set(mensajeError(otro)) });
    }
  }

  private terminar(ventaId: number): void {
    this.borradores.borrar(this.nombreBorrador);
    void this.router.navigate(['/ventas', ventaId], { replaceUrl: true, state: { compartir: true } });
  }

  private restaurar(b: Borrador): void {
    this.clave = b.clave;
    this.cantidades.set(b.cantidades);
    this.incluirDeuda.set(b.incluirDeuda);
    this.pagado.set(b.pagado);
    this.medio.set(b.medio ?? null);
    this.motivo.set(b.motivo);
    if (b.confirmar) {
      // Ya la había confirmado sin stock: se arma de nuevo el aviso con lo que figura ahora
      const lineas = this.datosPedido()?.items.map((i) => ({ id: i.productoId, nombre: i.producto, cantidad: i.cantidad }))
        ?? this.productos().filter((p) => b.cantidades[p.id]).map((p) => ({ id: p.id, nombre: p.nombre, cantidad: b.cantidades[p.id] }));
      this.faltantes.set(
        lineas.map((l) => ({
          productoId: l.id,
          producto: l.nombre,
          cantidad: l.cantidad,
          stock: this.productos().find((p) => p.id === l.id)?.stock ?? 0,
        })),
      );
    }
    this.avisoBorrador.set(true);
  }

  private cargar(): Observable<unknown> {
    const pedido$: Observable<Pedido | null> = this.pedido() ? this.http.get<Pedido>(`/api/pedidos/${this.pedido()}`) : of(null);
    return pedido$.pipe(
      switchMap((pedido) =>
        forkJoin({
          cliente: this.http.get<Cliente>(`/api/clientes/${pedido?.clienteId ?? this.cliente()}`),
          productos: this.http.get<Producto[]>('/api/productos'),
          stock: this.http.get<MiStock>('/api/mi-vehiculo/stock'),
        }).pipe(
          map(({ cliente, productos, stock }) => {
            const enVehiculo = new Map(stock.items.map((s) => [s.productoId, s.cantidad]));
            this.datosPedido.set(pedido);
            this.productos.set(productos.map((p) => ({ ...p, stock: enVehiculo.get(p.id) ?? 0 })));
            // Un producto que se desactivó mientras tanto ya no se puede vender
            const vigentes = new Set(productos.map((p) => p.id));
            this.cantidades.update((c) => Object.fromEntries(Object.entries(c).filter(([id]) => vigentes.has(+id))));
            this.sinVehiculo.set(!stock.patente);
            this.datosCliente.set(cliente);
          }),
        ),
      ),
    );
  }
}
