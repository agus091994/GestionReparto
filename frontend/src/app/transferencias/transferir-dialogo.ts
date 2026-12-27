import { HttpClient } from '@angular/common/http';
import { Component, computed, ElementRef, inject, output, signal, viewChild } from '@angular/core';
import { FormsModule } from '@angular/forms';

import { nuevaClave } from '../core/clave';
import { mensajeError } from '../core/errores';
import { Cliente, Vendedor } from '../core/modelos';
import { Sesion } from '../core/sesion';

/** El admin transfiere en el momento; el vendedor pide y el otro tiene que aceptar. */
@Component({
  selector: 'app-transferir-dialogo',
  imports: [FormsModule],
  template: `
    <dialog #dialogo aria-labelledby="titulo-transferir">
      <form class="formulario" (ngSubmit)="guardar()">
        <h2 id="titulo-transferir">
          Transferir {{ clientes().length === 1 ? 'cliente: ' + clientes()[0].nombre : clientes().length + ' clientes' }}
        </h2>
        <p class="suave">
          Pasa con su historial, su deuda y sus pedidos pendientes.
          {{ sesion.esAdmin() ? 'El vendedor actual deja de verlo.' : 'Sigue siendo tuyo hasta que el otro vendedor lo acepte.' }}
        </p>
        <label class="campo">
          Nuevo vendedor
          <select name="vendedor" [(ngModel)]="vendedor">
            <option [ngValue]="null" disabled>Elegí un vendedor</option>
            @for (v of opciones(); track v.id) {
              <option [ngValue]="v.id">{{ v.nombre }}</option>
            }
          </select>
          @if (listo() && !opciones().length) {
            <small>No hay otro vendedor activo.</small>
          }
        </label>
        <label class="campo">
          Motivo (opcional)
          <input name="motivo" maxlength="300" autocomplete="off" [(ngModel)]="motivo" />
        </label>
        @if (error()) {
          <p class="aviso-error" role="alert">{{ error() }}</p>
        }
        <div class="acciones">
          <button class="boton" [disabled]="guardando()">
            {{ guardando() ? 'Guardando…' : sesion.esAdmin() ? 'Transferir' : 'Pedir que lo acepte' }}
          </button>
          <button type="button" class="boton secundario" (click)="dialogo.close()">Cancelar</button>
        </div>
      </form>
    </dialog>
  `,
})
export class TransferirDialogo {
  readonly transferido = output<void>();

  private readonly http = inject(HttpClient);
  protected readonly sesion = inject(Sesion);
  private readonly dialogo = viewChild.required<ElementRef<HTMLDialogElement>>('dialogo');
  private readonly vendedores = signal<Vendedor[]>([]);
  protected readonly clientes = signal<Cliente[]>([]);
  /** Sin el vendedor que ya los tiene a todos. */
  protected readonly opciones = computed(() =>
    this.vendedores().filter((v) => this.clientes().some((c) => c.vendedorId !== v.id)),
  );
  protected readonly vendedor = signal<number | null>(null);
  protected readonly motivo = signal('');
  protected readonly listo = signal(false);
  protected readonly guardando = signal(false);
  protected readonly error = signal('');
  /** Se mantiene al reintentar, para no repetir la transferencia. */
  private clave = '';

  abrir(clientes: Cliente[]): void {
    this.clave = nuevaClave();
    this.clientes.set(clientes);
    this.vendedor.set(null);
    this.motivo.set('');
    this.error.set('');
    this.dialogo().nativeElement.showModal();
    this.http.get<Vendedor[]>('/api/vendedores').subscribe({
      next: (v) => {
        this.vendedores.set(v);
        this.listo.set(true);
      },
      error: (e) => this.error.set(mensajeError(e)),
    });
  }

  protected guardar(): void {
    if (this.guardando()) return;
    const vendedorId = this.vendedor();
    this.error.set(vendedorId === null ? 'Elegí el nuevo vendedor' : '');
    if (vendedorId === null) return;

    // Los que ya son de ese vendedor no hace falta pasarlos
    const ids = this.clientes().filter((c) => c.vendedorId !== vendedorId).map((c) => c.id);
    const comun = { vendedorId, motivo: this.motivo().trim() || null };
    const opciones = { headers: { 'Idempotency-Key': this.clave } };
    this.guardando.set(true);
    (this.sesion.esAdmin()
      ? this.http.post<unknown>('/api/transferencias/directa', { clienteIds: ids, ...comun }, opciones)
      : this.http.post<unknown>('/api/transferencias', { clienteId: ids[0], ...comun }, opciones)
    ).subscribe({
      next: () => {
        this.guardando.set(false);
        this.dialogo().nativeElement.close();
        this.transferido.emit();
      },
      error: (e) => {
        this.guardando.set(false);
        this.error.set(mensajeError(e));
      },
    });
  }
}
