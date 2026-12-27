import { HttpClient } from '@angular/common/http';
import { Component, computed, ElementRef, inject, input, output, signal, viewChild } from '@angular/core';
import { FormsModule } from '@angular/forms';

import { nuevaClave } from '../core/clave';
import { mensajeError } from '../core/errores';
import { Producto, StockProducto } from '../core/modelos';
import { normalizar } from '../core/texto';

type Tipo = 'CARGA' | 'DESCARGA' | 'DEVOLUCION' | 'AJUSTE';

const AYUDA: Record<Tipo, string> = {
  CARGA: 'Mercadería que sube al vehículo.',
  DESCARGA: 'Mercadería que baja del vehículo al depósito.',
  DEVOLUCION: 'Mercadería que un cliente devolvió y vuelve al vehículo.',
  AJUSTE: 'Corrige el stock: usá un número negativo para restar.',
};

@Component({
  selector: 'app-movimiento-dialogo',
  imports: [FormsModule],
  template: `
    <dialog #dialogo aria-labelledby="titulo-movimiento">
      <form class="formulario" (ngSubmit)="guardar()">
        <h2 id="titulo-movimiento">Registrar movimiento</h2>
        <label class="campo">
          Tipo
          <select name="tipo" [(ngModel)]="tipo">
            <option value="CARGA">Carga</option>
            <option value="DESCARGA">Descarga</option>
            <option value="DEVOLUCION">Devolución</option>
            <option value="AJUSTE">Ajuste</option>
          </select>
          <small>{{ ayuda() }}</small>
        </label>
        <label class="campo">
          Buscar producto
          <input type="search" name="buscar" [(ngModel)]="buscar" />
        </label>
        <ul>
          @for (p of visibles(); track p.id) {
            <li>
              <label [for]="'cant-' + p.id">
                {{ p.nombre }}
                <span class="suave">
                  Hay {{ actual(p.id) }}@if (cantidades()[p.id]) {, quedan {{ actual(p.id) + signo() * cantidades()[p.id]! }}}
                </span>
              </label>
              <input
                type="number"
                step="1"
                [id]="'cant-' + p.id"
                [name]="'cant-' + p.id"
                [min]="tipo() === 'AJUSTE' ? null : 0"
                [ngModel]="cantidades()[p.id]"
                (ngModelChange)="poner(p.id, $event)"
              />
            </li>
          } @empty {
            <li class="suave">No hay productos para mostrar.</li>
          }
        </ul>
        <label class="campo">
          Motivo{{ tipo() === 'AJUSTE' ? '' : ' (opcional)' }}
          <input name="motivo" maxlength="300" autocomplete="off" [(ngModel)]="motivo" />
        </label>
        @if (error()) {
          <p class="aviso-error" role="alert">{{ error() }}</p>
        }
        <div class="acciones">
          <button class="boton" [disabled]="guardando()">
            {{ guardando() ? 'Guardando…' : 'Registrar' + (elegidos() ? ' (' + elegidos() + ')' : '') }}
          </button>
          <button type="button" class="boton secundario" (click)="dialogo.close()">Cancelar</button>
        </div>
      </form>
    </dialog>
  `,
  styles: `
    ul { max-height: 40dvh; margin: 0; padding: 0; overflow-y: auto; list-style: none; border-block: 1px solid var(--linea); }
    li { display: flex; justify-content: space-between; align-items: center; gap: 1rem; padding: .5rem .25rem; }
    li label { display: grid; flex: 1; min-width: 0; overflow-wrap: anywhere; }
    li input { width: 6rem; min-height: var(--toque); padding: 0 .6rem; border: 1px solid var(--borde-campo); border-radius: var(--radio); font: inherit; text-align: right; }
  `,
})
export class MovimientoDialogo {
  readonly vehiculoId = input.required<number>();
  readonly stock = input.required<StockProducto[]>();
  readonly registrado = output<void>();

  private readonly http = inject(HttpClient);
  private readonly dialogo = viewChild.required<ElementRef<HTMLDialogElement>>('dialogo');
  private readonly productos = signal<Producto[]>([]);
  private readonly porProducto = computed(() => new Map(this.stock().map((s) => [s.productoId, s.cantidad])));

  protected readonly tipo = signal<Tipo>('CARGA');
  protected readonly buscar = signal('');
  protected readonly motivo = signal('');
  protected readonly cantidades = signal<Record<number, number | null>>({});
  protected readonly guardando = signal(false);
  protected readonly error = signal('');
  protected readonly ayuda = computed(() => AYUDA[this.tipo()]);
  protected readonly signo = computed(() => (this.tipo() === 'DESCARGA' ? -1 : 1));
  protected readonly elegidos = computed(() => Object.values(this.cantidades()).filter(Boolean).length);
  /** Un producto inactivo se muestra solo si todavía queda en el vehículo. */
  protected readonly visibles = computed(() => {
    const texto = normalizar(this.buscar());
    return this.productos().filter(
      (p) => (p.activo || this.porProducto().has(p.id)) && normalizar(p.nombre).includes(texto),
    );
  });
  /** Se mantiene al reintentar: si el primer intento llegó a guardarse, no se duplica. */
  private clave = '';

  abrir(): void {
    this.clave = nuevaClave();
    this.tipo.set('CARGA');
    this.buscar.set('');
    this.motivo.set('');
    this.cantidades.set({});
    this.error.set('');
    this.dialogo().nativeElement.showModal();
    this.http.get<Producto[]>('/api/productos').subscribe({
      next: (p) => this.productos.set(p),
      error: (e) => this.error.set(mensajeError(e)),
    });
  }

  protected actual(productoId: number): number {
    return this.porProducto().get(productoId) ?? 0;
  }

  protected poner(productoId: number, cantidad: number | null): void {
    this.cantidades.update((c) => ({ ...c, [productoId]: cantidad }));
  }

  protected guardar(): void {
    if (this.guardando()) return;
    const items = Object.entries(this.cantidades())
      .filter(([, cantidad]) => !!cantidad)
      .map(([id, cantidad]) => ({ productoId: +id, cantidad: cantidad! }));
    const problema = this.validar(items);
    this.error.set(problema);
    if (problema) return;

    this.guardando.set(true);
    this.http
      .post(
        `/api/vehiculos/${this.vehiculoId()}/movimientos`,
        { tipo: this.tipo(), items, motivo: this.motivo().trim() || null },
        { headers: { 'Idempotency-Key': this.clave } },
      )
      .subscribe({
        next: () => {
          this.guardando.set(false);
          this.dialogo().nativeElement.close();
          this.registrado.emit();
        },
        error: (e) => {
          this.guardando.set(false);
          this.error.set(mensajeError(e));
        },
      });
  }

  private validar(items: { cantidad: number }[]): string {
    if (!items.length) return 'Poné la cantidad de al menos un producto';
    if (items.some((i) => !Number.isInteger(i.cantidad))) return 'Las cantidades tienen que ser enteras';
    if (this.tipo() !== 'AJUSTE') {
      return items.some((i) => i.cantidad < 0) ? 'Las cantidades van en positivo. Para restar usá descarga o ajuste' : '';
    }
    return this.motivo().trim() ? '' : 'Indicá el motivo del ajuste';
  }
}
