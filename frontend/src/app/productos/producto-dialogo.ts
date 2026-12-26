import { CurrencyPipe, DatePipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Component, computed, DestroyRef, ElementRef, inject, output, signal, viewChild } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { concatMap, Observable, of, tap } from 'rxjs';

import { mensajeError } from '../core/errores';
import { CambioPrecio, Producto } from '../core/modelos';

const MAXIMO = 5 * 1024 * 1024;
const FORMATOS = ['image/jpeg', 'image/png', 'image/webp'];

@Component({
  selector: 'app-producto-dialogo',
  imports: [ReactiveFormsModule, CurrencyPipe, DatePipe],
  template: `
    <dialog #dialogo aria-labelledby="titulo-producto" (close)="cerrado()">
      <form class="formulario" [formGroup]="form" (ngSubmit)="guardar()">
        <h2 id="titulo-producto">{{ producto() ? 'Editar producto' : 'Nuevo producto' }}</h2>
        <label class="campo">
          Nombre
          <input formControlName="nombre" autocomplete="off" />
        </label>
        <label class="campo">
          Precio
          <input type="number" formControlName="precio" inputmode="decimal" min="0.01" step="0.01" />
        </label>
        <label class="campo">
          Descripción (opcional)
          <textarea formControlName="descripcion" rows="2"></textarea>
        </label>
        <div class="imagen">
          <img [src]="vista()" alt="Vista previa de la imagen" />
          <div class="formulario">
            <label class="campo">
              Imagen (opcional)
              <input #archivo type="file" accept="image/jpeg,image/png,image/webp" (change)="elegir(archivo.files?.[0])" />
              <small>JPG, PNG o WebP de hasta 5 MB</small>
            </label>
            @if (nueva() || (producto()?.imagen && !quitar())) {
              <button type="button" class="boton secundario" (click)="sacarImagen(archivo)">Quitar imagen</button>
            }
          </div>
        </div>
        @if (producto()) {
          <label class="check"><input type="checkbox" formControlName="activo" /> Activo</label>
          <details>
            <summary>Historial de precios</summary>
            @for (c of precios(); track $index) {
              <p>
                {{ c.anterior | currency: 'ARS' : 'symbol-narrow' }} a
                {{ c.nuevo | currency: 'ARS' : 'symbol-narrow' }}
                <span class="suave">{{ c.fecha | date: 'dd/MM/yyyy HH:mm' }}, {{ c.usuario }}</span>
              </p>
            } @empty {
              <p class="suave">El precio nunca cambió.</p>
            }
          </details>
        }
        @if (error()) {
          <p class="aviso-error" role="alert">{{ error() }}</p>
        }
        <div class="acciones">
          <button class="boton" [disabled]="guardando()">{{ guardando() ? 'Guardando…' : 'Guardar' }}</button>
          <button type="button" class="boton secundario" (click)="dialogo.close()">Cancelar</button>
        </div>
      </form>
    </dialog>
  `,
  styles: `
    .imagen { display: grid; grid-template-columns: 6rem 1fr; gap: 1rem; align-items: start; }
    .imagen img { width: 6rem; height: 6rem; object-fit: cover; border-radius: var(--radio); }
    input[type='file'] { min-width: 0; padding: .6rem; }
    summary { min-height: 48px; line-height: 48px; cursor: pointer; }
    details .suave { display: block; }
  `,
})
export class ProductoDialogo {
  readonly cambio = output<void>();

  private readonly http = inject(HttpClient);
  private readonly dialogo = viewChild.required<ElementRef<HTMLDialogElement>>('dialogo');
  private readonly archivo = viewChild.required<ElementRef<HTMLInputElement>>('archivo');

  protected readonly form = inject(NonNullableFormBuilder).group({
    nombre: ['', [Validators.required, Validators.maxLength(120)]],
    precio: [null as number | null, [Validators.required, Validators.min(0.01)]],
    descripcion: ['', Validators.maxLength(1000)],
    activo: [true],
  });
  protected readonly producto = signal<Producto | null>(null);
  protected readonly precios = signal<CambioPrecio[]>([]);
  protected readonly nueva = signal<{ archivo: File; url: string } | null>(null);
  protected readonly quitar = signal(false);
  protected readonly guardando = signal(false);
  protected readonly error = signal('');
  protected readonly vista = computed(
    () => this.nueva()?.url ?? (this.quitar() ? null : this.producto()?.miniatura) ?? 'producto.svg',
  );
  private guardoAlgo = false;

  constructor() {
    inject(DestroyRef).onDestroy(() => this.soltarNueva());
  }

  abrir(producto: Producto | null): void {
    this.producto.set(producto);
    this.precios.set([]);
    this.quitar.set(false);
    this.error.set('');
    this.guardoAlgo = false;
    this.soltarNueva();
    this.archivo().nativeElement.value = '';
    this.form.reset(producto ? { ...producto, descripcion: producto.descripcion ?? '' } : undefined);
    this.dialogo().nativeElement.showModal();
    if (producto) {
      this.http.get<CambioPrecio[]>(`/api/productos/${producto.id}/precios`).subscribe({
        next: (p) => this.precios.set(p),
        error: (e) => this.error.set(mensajeError(e)),
      });
    }
  }

  protected elegir(archivo: File | undefined): void {
    if (!archivo) return;
    this.soltarNueva();
    if (!FORMATOS.includes(archivo.type) || archivo.size > MAXIMO) {
      this.error.set('La imagen tiene que ser JPG, PNG o WebP y pesar hasta 5 MB');
      this.archivo().nativeElement.value = '';
      return;
    }
    this.error.set('');
    this.nueva.set({ archivo, url: URL.createObjectURL(archivo) });
  }

  protected sacarImagen(entrada: HTMLInputElement): void {
    entrada.value = '';
    if (this.nueva()) {
      this.soltarNueva();
    } else {
      this.quitar.set(true);
    }
  }

  protected guardar(): void {
    if (this.guardando()) return;
    if (this.form.invalid) {
      this.error.set('Completá el nombre y un precio mayor a cero');
      return;
    }
    this.error.set('');
    this.guardando.set(true);
    this.guardarDatos()
      .pipe(concatMap((p) => this.guardarImagen(p)))
      .subscribe({
        next: () => {
          this.guardando.set(false);
          this.dialogo().nativeElement.close();
        },
        error: (e) => {
          this.guardando.set(false);
          this.error.set(mensajeError(e));
        },
      });
  }

  /** Avisa también si se cerró después de guardar solo una parte (ej.: falló la imagen). */
  protected cerrado(): void {
    this.soltarNueva();
    if (this.guardoAlgo) this.cambio.emit();
  }

  private guardarDatos(): Observable<Producto> {
    const { nombre, descripcion, precio, activo } = this.form.getRawValue();
    const actual = this.producto();
    // Cada paso guardado actualiza "producto": si uno falla, reintentar no crea otro
    const anotar = tap((p: Producto) => {
      this.guardoAlgo = true;
      this.producto.set(p);
    });
    if (!actual) {
      return this.http.post<Producto>('/api/productos', { nombre, descripcion, precio }).pipe(anotar);
    }
    const url = `/api/productos/${actual.id}`;
    return this.http.put<Producto>(url, { nombre, descripcion }).pipe(
      anotar,
      concatMap((p) =>
        p.precio === precio ? of(p) : this.http.patch<Producto>(`${url}/precio`, { precio }).pipe(anotar),
      ),
      concatMap((p) =>
        p.activo === activo ? of(p) : this.http.patch<Producto>(`${url}/estado`, { activo }).pipe(anotar),
      ),
    );
  }

  private guardarImagen(p: Producto): Observable<Producto> {
    const url = `/api/productos/${p.id}/imagen`;
    const nueva = this.nueva();
    if (nueva) {
      const datos = new FormData();
      datos.append('archivo', nueva.archivo);
      return this.http.put<Producto>(url, datos);
    }
    return this.quitar() && p.imagen ? this.http.delete<Producto>(url) : of(p);
  }

  private soltarNueva(): void {
    const nueva = this.nueva();
    if (nueva) {
      URL.revokeObjectURL(nueva.url);
      this.nueva.set(null);
    }
  }
}
