import { afterNextRender, Component, DestroyRef, effect, ElementRef, inject, input, viewChild } from '@angular/core';
import * as L from 'leaflet';

import { crearMapa } from '../compartido/mapa';

export interface PuntoRuta {
  /** "3", o "1-3" si son varios pedidos en el mismo lugar. */
  numero: string;
  nombre: string;
  lat: number;
  lng: number;
  hecha: boolean;
}

/** Paradas numeradas, unidas en orden de visita con líneas rectas. */
@Component({
  selector: 'app-mapa-ruta',
  template: `<div #mapa role="application" aria-label="Mapa de la ruta"></div>`,
  styles: `
    div { height: 20rem; border: 1px solid var(--linea); border-radius: var(--radio); isolation: isolate; }
  `,
})
export class MapaRuta {
  readonly puntos = input.required<PuntoRuta[]>();

  private readonly elemento = viewChild.required<ElementRef<HTMLDivElement>>('mapa');
  private mapa?: L.Map;
  private capa?: L.LayerGroup;
  private encuadre = '';

  constructor() {
    afterNextRender(() => {
      this.mapa = crearMapa(this.elemento().nativeElement);
      this.dibujar(this.puntos());
    });
    effect(() => this.dibujar(this.puntos()));
    inject(DestroyRef).onDestroy(() => this.mapa?.remove());
  }

  private dibujar(puntos: PuntoRuta[]): void {
    if (!this.mapa) return;
    this.capa?.remove();
    this.capa = L.layerGroup().addTo(this.mapa);
    if (!puntos.length) return;
    L.polyline(puntos, { color: '#973311', weight: 3, opacity: 0.7, dashArray: '6 8' }).addTo(this.capa);
    for (const p of puntos) {
      const globo = document.createElement('span');
      globo.textContent = `${p.numero}. ${p.nombre}`;
      L.marker(p, {
        icon: L.divIcon({ className: `numero-parada${p.hecha ? ' hecha' : ''}`, html: p.numero, iconSize: [p.numero.length > 2 ? 46 : 30, 30] }),
        title: globo.textContent,
        alt: globo.textContent,
      })
        .bindPopup(globo)
        .addTo(this.capa);
    }
    // Reordenar no mueve el mapa que el usuario ya acomodó
    const encuadre = puntos.map((p) => `${p.lat},${p.lng}`).sort().join(' ');
    if (encuadre !== this.encuadre) this.mapa.fitBounds(L.latLngBounds(puntos), { padding: [30, 30], maxZoom: 16 });
    this.encuadre = encuadre;
  }
}
