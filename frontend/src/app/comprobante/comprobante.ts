import { Boleta, Linea, Pedido } from '../core/modelos';

/** Contenido de lo que se comparte, listo para mostrar como texto o como imagen. */
export interface Comprobante {
  negocio: string;
  titulo: 'Pedido' | 'Comprobante';
  numero: number;
  telefono: string;
  datos: [etiqueta: string, valor: string][];
  items: Linea[];
  /** El primero es el total de la operación. */
  importes: [etiqueta: string, valor: string][];
}

export const LEYENDA = 'Documento no válido como factura';

const PESOS = new Intl.NumberFormat('es-AR', { style: 'currency', currency: 'ARS', currencyDisplay: 'narrowSymbol' });

/** Con espacios comunes: el que usa Intl se ve mal en algunos chats. */
export const pesos = (importe: number) => PESOS.format(importe).replace(/\s/g, ' ');

const fechaHora = (iso: string) =>
  new Date(iso)
    .toLocaleString('es-AR', { day: '2-digit', month: '2-digit', year: 'numeric', hour: '2-digit', minute: '2-digit', hourCycle: 'h23' })
    .replace(',', '');

/** Sin pasar por Date: un día solo se correría por la zona horaria. */
const dia = (fecha: string) => fecha.split('-').reverse().join('/');

export function crearComprobante(origen: Boleta | Pedido, negocio: string): Comprobante {
  const base = { negocio, numero: origen.id, telefono: origen.telefono, items: origen.items };
  if ('fechaEntrega' in origen) {
    return {
      ...base,
      titulo: 'Pedido',
      datos: [
        ['Fecha', fechaHora(origen.creadoEn)],
        ['Entrega', dia(origen.fechaEntrega)],
        ['Cliente', origen.cliente],
        ['Vendedor', origen.creadoPor],
      ],
      importes: [['Total', pesos(origen.total)]],
    };
  }
  return {
    ...base,
    titulo: 'Comprobante',
    datos: [
      ['Fecha', fechaHora(origen.fecha)],
      ['Cliente', origen.cliente],
      ['Vendedor', origen.vendedor],
    ],
    importes: [
      ['Total', pesos(origen.total)],
      [origen.saldoAnterior < 0 ? 'Saldo a favor anterior' : 'Deuda anterior', pesos(Math.abs(origen.saldoAnterior))],
      ['Monto pagado', pesos(origen.pagado)],
      [origen.saldoPosterior < 0 ? 'Saldo a favor' : 'Saldo restante', pesos(Math.abs(origen.saldoPosterior))],
    ],
  };
}

export function comoTexto(c: Comprobante): string {
  return [
    `*${c.negocio}*`,
    `${c.titulo} N° ${c.numero}`,
    ...c.datos.map(([etiqueta, valor]) => `${etiqueta}: ${valor}`),
    '',
    ...c.items.map((i) => `${i.cantidad} x ${i.producto} (${pesos(i.precio)}): ${pesos((i.cantidad * Math.round(i.precio * 100)) / 100)}`),
    '',
    ...c.importes.map(([etiqueta, valor], i) => (i ? `${etiqueta}: ${valor}` : `*${etiqueta}: ${valor}*`)),
    '',
    `_${LEYENDA}_`,
  ].join('\n');
}

export const enlaceWhatsApp = (c: Comprobante) =>
  `https://wa.me/${c.telefono}?text=${encodeURIComponent(comoTexto(c))}`;
