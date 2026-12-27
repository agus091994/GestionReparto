import { Component, input, output } from '@angular/core';

import { hoy, manana } from '../core/fechas';

/** Botones para llevar una visita a otro día. */
@Component({
  selector: 'app-pasar-dia',
  template: `
    @if (desde() < hoy) {
      <button type="button" class="boton" [attr.aria-label]="'Pasar a hoy a ' + cliente()" [disabled]="ocupado()" (click)="pasado.emit(hoy)">Hoy</button>
    }
    @if (desde() !== manana) {
      <button type="button" class="boton secundario" [attr.aria-label]="'Pasar a mañana a ' + cliente()" [disabled]="ocupado()" (click)="pasado.emit(manana)">{{ desde() < hoy ? 'Mañana' : 'Pasar a mañana' }}</button>
    }
    <span class="otro">
      <button type="button" class="boton secundario" [attr.aria-label]="'Pasar a otro día a ' + cliente()" [disabled]="ocupado()" (click)="abrir(dia)">Otro día</button>
      <input #dia type="date" tabindex="-1" aria-hidden="true" [min]="hoy" (change)="elegir(dia)" />
    </span>
  `,
  styles: `
    :host { display: contents; }
    .otro { position: relative; }
    input { position: absolute; inset: auto 0 0; width: 100%; height: 1px; padding: 0; border: 0; opacity: 0; pointer-events: none; }
  `,
})
export class PasarDia {
  readonly cliente = input.required<string>();
  readonly desde = input.required<string>();
  readonly ocupado = input(false);
  readonly pasado = output<string>();
  protected readonly hoy = hoy();
  protected readonly manana = manana();

  protected abrir(campo: HTMLInputElement): void {
    campo.value = '';
    try {
      campo.showPicker();
    } catch {
      const dia = prompt('¿Qué día? Escribilo como AAAA-MM-DD', this.manana);
      if (dia) {
        campo.value = dia.trim();
        this.elegir(campo);
      }
    }
  }

  protected elegir(campo: HTMLInputElement): void {
    if (campo.value && campo.value !== this.desde()) this.pasado.emit(campo.value);
  }
}
