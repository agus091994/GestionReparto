import { HttpClient } from '@angular/common/http';
import { Component, inject, input, output, signal } from '@angular/core';

import { mensajeError } from '../core/errores';
import { DiasCliente } from '../core/modelos';

/** De lunes (1) a domingo (7). */
export const DIAS = ['Lun', 'Mar', 'Mié', 'Jue', 'Vie', 'Sáb', 'Dom'];
const NOMBRES = ['lunes', 'martes', 'miércoles', 'jueves', 'viernes', 'sábado', 'domingo'];

/** Los días fijos de un cliente. Cada toque se guarda en el momento. */
@Component({
  selector: 'app-dias-visita',
  template: `
    <div class="dias" role="group" [attr.aria-label]="'Días de visita de ' + dato().cliente">
      @for (d of dias; track d) {
        <button type="button" [attr.aria-label]="nombres[$index]" [attr.aria-pressed]="dato().dias.includes($index + 1)" [disabled]="guardando()" (click)="cambiar($index + 1)">{{ d }}</button>
      }
    </div>
    @if (error()) {
      <p class="aviso-error" role="alert">{{ error() }}</p>
    }
  `,
  styles: `
    :host { display: grid; gap: .5rem; }
    .dias { display: grid; grid-template-columns: repeat(7, minmax(0, 3.25rem)); gap: .3rem; }
    button { min-height: var(--toque); padding: 0; border: 1px solid var(--borde-campo); border-radius: var(--radio); background: var(--panel); color: var(--tinta-suave); font: inherit; font-size: .85rem; cursor: pointer; }
    button[aria-pressed='true'] { background: var(--primario); border-color: var(--primario); color: #fff; font-weight: 700; }
  `,
})
export class DiasVisita {
  readonly dato = input.required<DiasCliente>();
  readonly cambiado = output<DiasCliente>();
  private readonly http = inject(HttpClient);
  protected readonly dias = DIAS;
  protected readonly nombres = NOMBRES;
  protected readonly guardando = signal(false);
  protected readonly error = signal('');

  protected cambiar(dia: number): void {
    const { clienteId, dias } = this.dato();
    this.guardando.set(true);
    this.error.set('');
    this.http
      .put<DiasCliente>(`/api/rutas/dias/${clienteId}`, {
        dias: dias.includes(dia) ? dias.filter((d) => d !== dia) : [...dias, dia],
      })
      .subscribe({
        next: (r) => {
          this.guardando.set(false);
          this.cambiado.emit(r);
        },
        error: (e) => {
          this.guardando.set(false);
          this.error.set(mensajeError(e));
        },
      });
  }
}
