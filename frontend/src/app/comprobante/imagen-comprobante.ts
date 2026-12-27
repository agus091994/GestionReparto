import { Injectable } from '@angular/core';

import { Comprobante, LEYENDA, pesos } from './comprobante';

const ANCHO = 540;
const MARGEN = 32;
const FUENTE = 'system-ui, -apple-system, "Segoe UI", Roboto, sans-serif';
/** Los celulares no pueden dibujar imágenes más grandes que esto. */
const MAXIMO_PIXELES = 16_000_000;

interface Estilo {
  tamano: number;
  color?: string;
  negrita?: boolean;
}

/** Dibuja el comprobante en el propio equipo, sin servicios externos. */
@Injectable({ providedIn: 'root' })
export class ImagenComprobante {
  async generar(c: Comprobante): Promise<Blob> {
    const lienzo = document.createElement('canvas');
    const g = lienzo.getContext('2d');
    if (!g) throw new Error('El navegador no permite generar la imagen');
    const alto = this.dibujar(g, c, false);
    const escala = Math.min(2, Math.sqrt(MAXIMO_PIXELES / (ANCHO * alto)));
    lienzo.width = Math.floor(ANCHO * escala);
    lienzo.height = Math.floor(alto * escala);
    g.scale(escala, escala);
    g.fillStyle = '#fff';
    g.fillRect(0, 0, ANCHO, alto);
    this.dibujar(g, c, true);
    return new Promise((listo, fallo) =>
      lienzo.toBlob((b) => (b ? listo(b) : fallo(new Error('No se pudo generar la imagen'))), 'image/png'),
    );
  }

  /** Recorre el diseño una vez para medir el alto y otra para pintar. */
  private dibujar(g: CanvasRenderingContext2D, c: Comprobante, pintar: boolean): number {
    let y = MARGEN;
    const derecha = ANCHO - MARGEN;
    const util = ANCHO - MARGEN * 2;
    g.textBaseline = 'top';

    const preparar = ({ tamano, color = '#14272e', negrita }: Estilo) => {
      g.font = `${negrita ? 700 : 400} ${tamano}px ${FUENTE}`;
      g.fillStyle = color;
    };
    const parrafo = (texto: string, estilo: Estilo, ancho = util) => {
      preparar(estilo);
      for (const linea of partir(g, texto, ancho)) {
        if (pintar) {
          g.textAlign = 'left';
          g.fillText(linea, MARGEN, y);
        }
        y += estilo.tamano * 1.35;
      }
    };
    const fila = (izquierda: string, valor: string, estilo: Estilo) => {
      preparar(estilo);
      const anchoValor = g.measureText(valor).width;
      if (pintar) {
        g.textAlign = 'right';
        g.fillText(valor, derecha, y);
      }
      parrafo(izquierda, estilo, util - anchoValor - 16);
    };
    const separador = () => {
      y += 12;
      if (pintar) {
        g.fillStyle = '#d5dedc';
        g.fillRect(MARGEN, y, util, 1);
      }
      y += 14;
    };

    parrafo(c.negocio, { tamano: 28, negrita: true, color: '#0b5c63' });
    y += 4;
    parrafo(`${c.titulo} N° ${c.numero}`, { tamano: 20, negrita: true });
    y += 6;
    c.datos.forEach(([etiqueta, valor]) => parrafo(`${etiqueta}: ${valor}`, { tamano: 17 }));
    separador();
    for (const item of c.items) {
      fila(item.producto, pesos((item.cantidad * Math.round(item.precio * 100)) / 100), { tamano: 18 });
      parrafo(`${item.cantidad} x ${pesos(item.precio)}`, { tamano: 15, color: '#52666e' });
      y += 6;
    }
    separador();
    c.importes.forEach(([etiqueta, valor], i) => {
      fila(etiqueta, valor, i ? { tamano: 18 } : { tamano: 24, negrita: true });
      y += 4;
    });
    separador();
    parrafo(LEYENDA, { tamano: 14, color: '#52666e' });
    return Math.ceil(y + MARGEN - 8);
  }
}

/** Corta en renglones por palabra, y por letra si una sola palabra no entra. */
function partir(g: CanvasRenderingContext2D, texto: string, ancho: number): string[] {
  const lineas: string[] = [];
  let actual = '';
  for (const palabra of texto.split(/\s+/)) {
    const prueba = actual ? `${actual} ${palabra}` : palabra;
    if (g.measureText(prueba).width <= ancho) {
      actual = prueba;
      continue;
    }
    if (actual) lineas.push(actual);
    actual = '';
    for (const letra of palabra) {
      if (actual && g.measureText(actual + letra).width > ancho) {
        lineas.push(actual);
        actual = '';
      }
      actual += letra;
    }
  }
  return [...lineas, actual];
}
