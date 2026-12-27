import * as L from 'leaflet';

const ARGENTINA: L.LatLngTuple = [-36.5, -62];

/** Mapa de OpenStreetMap, con todo el país a la vista. */
export function crearMapa(elemento: HTMLElement): L.Map {
  const mapa = L.map(elemento).setView(ARGENTINA, 4);
  L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
    maxZoom: 19,
    attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>',
  }).addTo(mapa);
  return mapa;
}
