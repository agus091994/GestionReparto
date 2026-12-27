/** Suma en centavos enteros: con decimales, 0.1 + 0.2 no da 0.3. */
const centavos = (importe: number) => Math.round(importe * 100);

export const sumar = (...importes: number[]) => importes.reduce((s, i) => s + centavos(i), 0) / 100;

export const totalDe = (lineas: { precio: number; cantidad: number }[]) =>
  lineas.reduce((s, l) => s + centavos(l.precio) * l.cantidad, 0) / 100;

/** Igual que el backend: la deuda se suma si se eligió; un saldo a favor se descuenta siempre. */
export const aCobrar = (total: number, saldo: number, incluirDeuda: boolean) =>
  saldo > 0 && !incluirDeuda ? total : Math.max(sumar(total, saldo), 0);

export const tieneCentavosValidos = (importe: number) =>
  Math.abs(importe * 100 - Math.round(importe * 100)) < 1e-6;
