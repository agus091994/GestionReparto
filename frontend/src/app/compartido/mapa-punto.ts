import { afterNextRender, Component, DestroyRef, effect, ElementRef, inject, input, output, viewChild } from '@angular/core';
import * as L from 'leaflet';

export interface Punto {
  lat: number;
  lng: number;
}

const ARGENTINA: L.LatLngTuple = [-36.5, -62];

/** Muestra un punto en el mapa. Si es editable, se elige tocando el mapa. */
@Component({
  selector: 'app-mapa-punto',
  template: `<div #mapa role="application" aria-label="Mapa de la ubicación"></div>`,
  styles: `
    div { height: 16rem; border: 1px solid var(--linea); border-radius: var(--radio); isolation: isolate; }
  `,
})
export class MapaPunto {
  readonly punto = input<Punto | null>(null);
  readonly editable = input(false);
  readonly elegido = output<Punto>();

  private readonly elemento = viewChild.required<ElementRef<HTMLDivElement>>('mapa');
  private mapa?: L.Map;
  private marca?: L.CircleMarker;

  constructor() {
    afterNextRender(() => {
      this.mapa = L.map(this.elemento().nativeElement).setView(ARGENTINA, 4);
      L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
        maxZoom: 19,
        attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>',
      }).addTo(this.mapa);
      this.mapa.on('click', (e) => {
        if (this.editable()) {
          const { lat, lng } = e.latlng.wrap();
          this.elegido.emit({ lat: +lat.toFixed(6), lng: +lng.toFixed(6) });
        }
      });
      this.dibujar(this.punto());
    });
    effect(() => this.dibujar(this.punto()));
    inject(DestroyRef).onDestroy(() => this.mapa?.remove());
  }

  private dibujar(punto: Punto | null): void {
    if (!this.mapa) return;
    this.marca?.remove();
    this.marca = undefined;
    if (punto) {
      this.marca = L.circleMarker(punto, {
        radius: 10,
        color: '#fff',
        weight: 3,
        fillColor: '#b3261e',
        fillOpacity: 1,
      }).addTo(this.mapa);
      this.mapa.setView(punto, Math.max(this.mapa.getZoom(), 16));
    }
  }
}
