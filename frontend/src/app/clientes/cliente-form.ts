import { HttpClient } from '@angular/common/http';
import { Component, inject, input, OnInit, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';

import { MapaPunto, Punto } from '../compartido/mapa-punto';
import { mensajeError } from '../core/errores';
import { Cliente, Vendedor } from '../core/modelos';
import { Sesion } from '../core/sesion';
import { SelectorDias } from '../ruta/selector-dias';

@Component({
  selector: 'app-cliente-form',
  imports: [ReactiveFormsModule, RouterLink, MapaPunto, SelectorDias],
  template: `
    <h1>{{ id() ? 'Editar cliente' : 'Nuevo cliente' }}</h1>
    <form class="formulario" [formGroup]="form" (ngSubmit)="guardar()">
      <label class="campo">
        Nombre
        <input formControlName="nombre" autocomplete="off" />
      </label>
      <label class="campo">
        Teléfono
        <input type="tel" formControlName="telefono" autocomplete="off" />
        <small>549 + área + número, sin 0 ni 15. Ejemplo: 5491155551234</small>
      </label>
      <label class="campo">
        Dirección
        <input formControlName="direccion" autocomplete="off" />
      </label>
      @if (sesion.esAdmin() && !id()) {
        <label class="campo">
          Vendedor asignado
          <select formControlName="vendedorId">
            <option [ngValue]="null">Elegí un vendedor</option>
            @for (v of vendedores(); track v.id) {
              <option [ngValue]="v.id">{{ v.nombre }}</option>
            }
          </select>
        </label>
      }
      @if (!id()) {
        <div class="bloque">
          <strong>Días de visita (opcional)</strong>
          <p class="suave">Los días que elijas va a aparecer en la ruta. Se pueden cambiar después.</p>
          <app-selector-dias [elegidos]="dias()" (cambiado)="dias.set($event)" />
        </div>
      }
      <div class="bloque">
        <strong>Ubicación (opcional)</strong>
        <p class="suave">Tocá el mapa para marcarla, o usá tu ubicación si estás en el lugar.</p>
        <app-mapa-punto [punto]="punto()" [editable]="true" (elegido)="punto.set($event)" />
        <div class="acciones">
          <button type="button" class="boton secundario" [disabled]="ubicando()" (click)="usarGps()">
            {{ ubicando() ? 'Buscando…' : 'Usar mi ubicación' }}
          </button>
          @if (punto()) {
            <button type="button" class="boton secundario" (click)="punto.set(null)">Quitar ubicación</button>
          }
        </div>
        @if (avisoGps()) {
          <p class="aviso-error" role="alert">{{ avisoGps() }}</p>
        }
      </div>
      <label class="campo">
        Notas
        <textarea formControlName="notas" rows="3"></textarea>
      </label>
      @if (error()) {
        <p class="aviso-error" role="alert">{{ error() }}</p>
      }
      <div class="acciones">
        <button class="boton" [disabled]="guardando() || !listo()">{{ guardando() ? 'Guardando…' : 'Guardar' }}</button>
        <a class="boton secundario" [routerLink]="id() ? ['/clientes', id()] : '/clientes'">Cancelar</a>
      </div>
    </form>
  `,
  styles: `
    :host { display: grid; gap: 1.25rem; max-width: 36rem; }
    .bloque { display: grid; gap: .6rem; }
  `,
})
export class ClienteForm implements OnInit {
  readonly id = input<string>();

  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);
  protected readonly sesion = inject(Sesion);

  protected readonly form = inject(NonNullableFormBuilder).group({
    nombre: ['', [Validators.required, Validators.maxLength(120)]],
    telefono: ['', Validators.required],
    direccion: ['', [Validators.required, Validators.maxLength(200)]],
    notas: ['', Validators.maxLength(1000)],
    vendedorId: [null as number | null],
  });
  protected readonly punto = signal<Punto | null>(null);
  protected readonly dias = signal<number[]>([]);
  protected readonly vendedores = signal<Vendedor[]>([]);
  protected readonly listo = signal(false);
  protected readonly guardando = signal(false);
  protected readonly ubicando = signal(false);
  protected readonly avisoGps = signal('');
  protected readonly error = signal('');

  ngOnInit(): void {
    if (this.id()) {
      this.http.get<Cliente>(`/api/clientes/${this.id()}`).subscribe({
        next: (c) => {
          this.form.patchValue({ ...c, notas: c.notas ?? '' });
          if (c.latitud != null && c.longitud != null) {
            this.punto.set({ lat: c.latitud, lng: c.longitud });
          }
          this.listo.set(true);
        },
        error: (e) => this.error.set(mensajeError(e)),
      });
      return;
    }
    this.listo.set(true);
    if (this.sesion.esAdmin()) {
      this.http.get<Vendedor[]>('/api/vendedores').subscribe({
        next: (v) => this.vendedores.set(v),
        error: (e) => this.error.set(mensajeError(e)),
      });
    }
  }

  protected usarGps(): void {
    this.avisoGps.set('');
    if (!navigator.geolocation) {
      this.avisoGps.set('Este navegador no permite usar la ubicación. Marcala en el mapa.');
      return;
    }
    this.ubicando.set(true);
    navigator.geolocation.getCurrentPosition(
      ({ coords }) => {
        this.punto.set({ lat: +coords.latitude.toFixed(6), lng: +coords.longitude.toFixed(6) });
        this.ubicando.set(false);
      },
      () => {
        this.avisoGps.set('No se pudo obtener la ubicación. Revisá el permiso o marcala en el mapa.');
        this.ubicando.set(false);
      },
      { enableHighAccuracy: true, timeout: 15000 },
    );
  }

  protected guardar(): void {
    if (this.guardando() || !this.listo()) return;
    const v = this.form.getRawValue();
    if (this.form.invalid || (this.sesion.esAdmin() && !this.id() && !v.vendedorId)) {
      this.error.set(
        this.sesion.esAdmin() && !this.id()
          ? 'Completá el nombre, el teléfono, la dirección y el vendedor'
          : 'Completá el nombre, el teléfono y la dirección',
      );
      return;
    }
    const datos = { ...v, latitud: this.punto()?.lat ?? null, longitud: this.punto()?.lng ?? null };
    const pedido = this.id()
      ? this.http.put<Cliente>(`/api/clientes/${this.id()}`, datos)
      : this.http.post<Cliente>('/api/clientes', { ...datos, dias: this.dias() });
    this.error.set('');
    this.guardando.set(true);
    pedido.subscribe({
      next: (c) => this.router.navigate(['/clientes', c.id]),
      error: (e) => {
        this.error.set(mensajeError(e));
        this.guardando.set(false);
      },
    });
  }
}
