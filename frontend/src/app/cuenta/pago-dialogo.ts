import { HttpClient } from '@angular/common/http';
import { Component, computed, ElementRef, inject, input, output, signal, viewChild } from '@angular/core';
import { FormsModule } from '@angular/forms';

import { Saldo } from '../compartido/saldo';
import { Borradores } from '../core/borradores';
import { nuevaClave } from '../core/clave';
import { sumar, tieneCentavosValidos } from '../core/dinero';
import { mensajeError } from '../core/errores';
import { Cliente, MedioPago } from '../core/modelos';
import { Coordenadas, ubicacionActual } from '../core/ubicacion';
import { SelectorMedio } from './medio-pago';

@Component({
  selector: 'app-pago-dialogo',
  imports: [FormsModule, Saldo, SelectorMedio],
  template: `
    <dialog #dialogo aria-labelledby="titulo-pago">
      <form class="formulario" (ngSubmit)="guardar()">
        <h2 id="titulo-pago">Registrar pago</h2>
        @if (recuperado()) {
          <p class="aviso">Quedó un pago sin confirmar por un corte. Reintentá: si ya se había registrado, no se duplica.</p>
        }
        <p>{{ cliente().nombre }}: <app-saldo [valor]="cliente().saldo" /></p>
        <label class="campo">
          Importe
          <input type="number" name="importe" inputmode="decimal" min="0.01" step="0.01" [(ngModel)]="importe" />
        </label>
        @if (cliente().saldo > 0) {
          <div><button type="button" class="boton secundario" (click)="importe.set(cliente().saldo)">Paga todo</button></div>
        }
        <app-medio-pago [(medio)]="medio" />
        @if (importe()) {
          <p>Cómo queda: <app-saldo [valor]="restante()" /></p>
        }
        @if (error()) {
          <p class="aviso-error" role="alert">{{ error() }}</p>
        }
        <div class="acciones">
          <button class="boton" [disabled]="guardando()">{{ guardando() ? 'Guardando…' : 'Registrar pago' }}</button>
          <button type="button" class="boton secundario" (click)="dialogo.close()">Cancelar</button>
        </div>
      </form>
    </dialog>
  `,
})
export class PagoDialogo {
  readonly cliente = input.required<Cliente>();
  readonly registrado = output<void>();

  private readonly http = inject(HttpClient);
  private readonly borradores = inject(Borradores);
  private readonly dialogo = viewChild.required<ElementRef<HTMLDialogElement>>('dialogo');
  protected readonly importe = signal<number | null>(null);
  protected readonly medio = signal<MedioPago | null>(null);
  protected readonly recuperado = signal(false);
  protected readonly guardando = signal(false);
  protected readonly error = signal('');
  protected readonly restante = computed(() => sumar(this.cliente().saldo, -(this.importe() ?? 0)));
  private clave = '';
  private ubicacion: Coordenadas = { latitud: null, longitud: null };

  abrir(): void {
    const previo = this.borradores.leer<{ clave: string; importe: number; medio?: MedioPago }>(this.nombreBorrador);
    this.clave = previo?.clave ?? nuevaClave();
    this.importe.set(previo?.importe ?? null);
    this.medio.set(previo?.medio ?? null);
    this.recuperado.set(!!previo);
    this.error.set('');
    void ubicacionActual().then((u) => (this.ubicacion = u));
    this.dialogo().nativeElement.showModal();
  }

  protected guardar(): void {
    if (this.guardando()) return;
    const importe = this.importe();
    if (!importe || importe < 0 || !tieneCentavosValidos(importe)) {
      this.error.set('Poné un importe mayor a cero');
      return;
    }
    const medio = this.medio();
    if (!medio) {
      this.error.set('Indicá si pagó en efectivo o electrónico');
      return;
    }
    this.borradores.guardar(this.nombreBorrador, { clave: this.clave, importe, medio });
    this.error.set('');
    this.guardando.set(true);
    this.http
      .post('/api/pagos', { clienteId: this.cliente().id, importe, medio, ...this.ubicacion }, { headers: { 'Idempotency-Key': this.clave } })
      .subscribe({
        next: () => {
          this.borradores.borrar(this.nombreBorrador);
          this.guardando.set(false);
          this.dialogo().nativeElement.close();
          this.registrado.emit();
        },
        error: (e) => {
          this.borradores.borrarSiFueRechazada(this.nombreBorrador, e);
          this.guardando.set(false);
          this.error.set(mensajeError(e));
        },
      });
  }

  private get nombreBorrador(): string {
    return `pago-${this.cliente().id}`;
  }
}
