import { HttpClient } from '@angular/common/http';
import { Component, computed, DestroyRef, ElementRef, inject, signal, viewChild } from '@angular/core';
import { catchError, firstValueFrom, map, of } from 'rxjs';

import { Boleta, Pedido } from '../core/modelos';
import { comoTexto, Comprobante, crearComprobante, enlaceWhatsApp } from './comprobante';
import { ImagenComprobante } from './imagen-comprobante';

/** Indica si se llegó acá recién confirmada la operación. Vale una vez: al recargar no se repite. */
export function recienConfirmado(): boolean {
  const estado = history.state as { compartir?: boolean } | null;
  if (!estado?.compartir) return false;
  history.replaceState({ ...estado, compartir: false }, '');
  return true;
}

/** Se abre con la operación ya guardada: nada de lo que falle acá la afecta. */
@Component({
  selector: 'app-compartir-dialogo',
  template: `
    <dialog #dialogo aria-labelledby="titulo-compartir" (close)="soltar()">
      <div class="formulario">
        @if (comprobante(); as c) {
          <h2 id="titulo-compartir">
            {{ nuevo() ? (c.titulo === 'Pedido' ? 'Pedido guardado' : 'Venta guardada') : 'Compartir ' + c.titulo.toLowerCase() }}
          </h2>
          @if (imagen(); as i) {
            <img [src]="i.url" [alt]="texto()" />
          } @else if (sinImagen()) {
            <pre>{{ texto() }}</pre>
          } @else {
            <p class="suave">Preparando la vista previa…</p>
          }
          @if (aviso()) {
            <p class="aviso" role="status">{{ aviso() }}</p>
          }
          <div class="acciones">
            <a class="boton" [href]="whatsapp()" target="_blank" rel="noopener">WhatsApp</a>
            <button type="button" class="boton secundario" [disabled]="!imagen()" (click)="compartirImagen()">Compartir imagen</button>
            <button type="button" class="boton secundario" (click)="dialogo.close()">{{ nuevo() ? 'Omitir' : 'Cerrar' }}</button>
          </div>
        }
      </div>
    </dialog>
  `,
  styles: `
    img, pre { width: 100%; max-height: 55dvh; margin: 0; border: 1px solid var(--linea); border-radius: var(--radio); }
    img { object-fit: contain; background: #fff; }
    pre { padding: .75rem; overflow: auto; font: inherit; white-space: pre-wrap; }
  `,
})
export class CompartirDialogo {
  private readonly http = inject(HttpClient);
  private readonly generador = inject(ImagenComprobante);
  private readonly dialogo = viewChild.required<ElementRef<HTMLDialogElement>>('dialogo');

  protected readonly comprobante = signal<Comprobante | null>(null);
  protected readonly nuevo = signal(false);
  protected readonly imagen = signal<{ archivo: File; url: string } | null>(null);
  protected readonly sinImagen = signal(false);
  protected readonly aviso = signal('');
  protected readonly texto = computed(() => (this.comprobante() ? comoTexto(this.comprobante()!) : ''));
  protected readonly whatsapp = computed(() => (this.comprobante() ? enlaceWhatsApp(this.comprobante()!) : ''));

  constructor() {
    inject(DestroyRef).onDestroy(() => this.soltar());
  }

  async abrir(origen: Boleta | Pedido, nuevo = false): Promise<void> {
    // Sin el nombre del negocio se puede compartir igual
    const negocio = await firstValueFrom(
      this.http.get<{ nombre: string }>('/api/negocio').pipe(map((n) => n.nombre), catchError(() => of('Mi Negocio'))),
    );
    this.soltar();
    this.aviso.set('');
    this.sinImagen.set(false);
    this.nuevo.set(nuevo);
    const comprobante = crearComprobante(origen, negocio);
    this.comprobante.set(comprobante);
    const dialogo = this.dialogo().nativeElement;
    // Si la pantalla se cerró mientras tanto, ya no hay dónde mostrarlo
    if (!dialogo.isConnected) return;
    dialogo.showModal();
    // La imagen se prepara antes: el menú de compartir solo se abre como respuesta directa a un toque
    try {
      const png = await this.generador.generar(comprobante);
      if (this.comprobante() !== comprobante) return;
      const nombre = `${comprobante.titulo.toLowerCase()}-${comprobante.numero}.png`;
      this.imagen.set({ archivo: new File([png], nombre, { type: 'image/png' }), url: URL.createObjectURL(png) });
    } catch {
      this.sinImagen.set(true);
      this.aviso.set('No se pudo generar la imagen. Podés mandarlo como texto por WhatsApp.');
    }
  }

  protected async compartirImagen(): Promise<void> {
    const imagen = this.imagen();
    if (!imagen) return;
    const datos = { files: [imagen.archivo] };
    if (navigator.canShare?.(datos)) {
      try {
        await navigator.share(datos);
        return;
      } catch (e) {
        // Cerrar el menú sin elegir no es un error
        if ((e as DOMException).name === 'AbortError') return;
      }
    }
    const enlace = document.createElement('a');
    enlace.href = imagen.url;
    enlace.download = imagen.archivo.name;
    enlace.click();
    this.aviso.set('Se descargó la imagen: este navegador no permite compartirla directamente.');
  }

  protected soltar(): void {
    const imagen = this.imagen();
    if (imagen) URL.revokeObjectURL(imagen.url);
    this.imagen.set(null);
    this.comprobante.set(null);
  }
}
