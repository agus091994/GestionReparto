import { Component, input, output } from '@angular/core';

/** De lunes (1) a domingo (7). */
export const DIAS = ['Lun', 'Mar', 'Mié', 'Jue', 'Vie', 'Sáb', 'Dom'];
const NOMBRES = ['lunes', 'martes', 'miércoles', 'jueves', 'viernes', 'sábado', 'domingo'];

/** Los siete días como botones. Avisa cómo quedan, sin guardar nada. */
@Component({
  selector: 'app-selector-dias',
  template: `
    <div class="dias" role="group" [attr.aria-label]="etiqueta()">
      @for (d of dias; track d) {
        <button type="button" [attr.aria-label]="nombres[$index]" [attr.aria-pressed]="elegidos().includes($index + 1)" [disabled]="ocupado()" (click)="cambiar($index + 1)">{{ d }}</button>
      }
    </div>
  `,
  styles: `
    .dias { display: grid; grid-template-columns: repeat(7, minmax(0, 3.25rem)); gap: .3rem; }
    button { min-height: var(--toque); padding: 0; border: 1px solid var(--borde-campo); border-radius: var(--radio); background: var(--panel); color: var(--tinta-suave); font: inherit; font-size: .85rem; cursor: pointer; }
    button[aria-pressed='true'] { background: var(--primario); border-color: var(--primario); color: #fff; font-weight: 700; }
  `,
})
export class SelectorDias {
  readonly elegidos = input.required<number[]>();
  readonly etiqueta = input('Días de visita');
  readonly ocupado = input(false);
  readonly cambiado = output<number[]>();
  protected readonly dias = DIAS;
  protected readonly nombres = NOMBRES;

  protected cambiar(dia: number): void {
    const elegidos = this.elegidos();
    this.cambiado.emit(elegidos.includes(dia) ? elegidos.filter((d) => d !== dia) : [...elegidos, dia]);
  }
}
