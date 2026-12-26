import { CurrencyPipe } from '@angular/common';
import { Component, input } from '@angular/core';

@Component({
  selector: 'app-saldo',
  imports: [CurrencyPipe],
  template: `
    @if (valor() > 0) {
      <span class="debe">Debe {{ valor() | currency: 'ARS' : 'symbol-narrow' }}</span>
    } @else if (valor() < 0) {
      <span class="a-favor">A favor {{ -valor() | currency: 'ARS' : 'symbol-narrow' }}</span>
    } @else {
      <span class="suave">Al día</span>
    }
  `,
})
export class Saldo {
  readonly valor = input.required<number>();
}
