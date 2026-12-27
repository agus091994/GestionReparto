import { Pipe, PipeTransform } from '@angular/core';

/** Importe compacto para tableros: muestra los centavos solo si los hay. */
@Pipe({ name: 'pesos' })
export class Pesos implements PipeTransform {
  transform(importe: number): string {
    const numero = Math.abs(importe).toLocaleString('es-AR', {
      minimumFractionDigits: Number.isInteger(importe) ? 0 : 2,
      maximumFractionDigits: 2,
      useGrouping: true,
    });
    return `${importe < 0 ? '-' : ''}$${numero}`;
  }
}
