import { HttpClient } from '@angular/common/http';
import { Component, inject, input, output, signal } from '@angular/core';

import { mensajeError } from '../core/errores';
import { DiasCliente } from '../core/modelos';
import { SelectorDias } from './selector-dias';

/** Los días fijos de un cliente. Cada toque se guarda en el momento. */
@Component({
  selector: 'app-dias-visita',
  imports: [SelectorDias],
  template: `
    <app-selector-dias [elegidos]="dato().dias" [etiqueta]="'Días de visita de ' + dato().cliente" [ocupado]="guardando()" (cambiado)="guardar($event)" />
    @if (error()) {
      <p class="aviso-error" role="alert">{{ error() }}</p>
    }
  `,
  styles: `:host { display: grid; gap: .5rem; }`,
})
export class DiasVisita {
  readonly dato = input.required<DiasCliente>();
  readonly cambiado = output<DiasCliente>();
  private readonly http = inject(HttpClient);
  protected readonly guardando = signal(false);
  protected readonly error = signal('');

  protected guardar(dias: number[]): void {
    this.guardando.set(true);
    this.error.set('');
    this.http.put<DiasCliente>(`/api/rutas/dias/${this.dato().clienteId}`, { dias }).subscribe({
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
