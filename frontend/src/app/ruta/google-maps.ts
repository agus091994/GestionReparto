import { Parada } from '../core/modelos';

const BASE = 'https://www.google.com/maps/dir/?api=1&travelmode=driving';
/** Un enlace de Google Maps admite el destino y hasta 9 paradas intermedias. */
const POR_TRAMO = 10;

const coordenadas = (p: Parada) => `${p.latitud},${p.longitud}`;

/** Hasta una parada, desde donde esté el equipo. Sin coordenadas busca la dirección. */
export function comoLlegar(p: Parada): string {
  return `${BASE}&destination=${encodeURIComponent(p.latitud === null ? p.direccion : coordenadas(p))}`;
}

/** Un enlace por cada 10 paradas ubicadas. Cada tramo sale de donde esté el equipo al abrirlo. */
export function tramos(paradas: Parada[]): string[] {
  // Varios clientes seguidos en el mismo lugar son una sola visita
  const ubicadas = paradas
    .filter((p) => p.latitud !== null)
    .map(coordenadas)
    .filter((c, i, todas) => c !== todas[i - 1]);
  const lista: string[] = [];
  for (let i = 0; i < ubicadas.length; i += POR_TRAMO) {
    const puntos = ubicadas.slice(i, i + POR_TRAMO);
    const destino = puntos.pop()!;
    const intermedias = puntos.length ? `&waypoints=${encodeURIComponent(puntos.join('|'))}` : '';
    lista.push(`${BASE}&destination=${encodeURIComponent(destino)}${intermedias}`);
  }
  return lista;
}
