import { HttpClient } from '@angular/common/http';
import { Component, ElementRef, inject, output, signal, viewChild } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';

import { mensajeError } from '../core/errores';
import { Vehiculo, Vendedor } from '../core/modelos';

@Component({
  selector: 'app-vehiculo-dialogo',
  imports: [ReactiveFormsModule],
  template: `
    <dialog #dialogo aria-labelledby="titulo-vehiculo">
      <form class="formulario" [formGroup]="form" (ngSubmit)="guardar()">
        <h2 id="titulo-vehiculo">{{ vehiculo() ? 'Editar vehículo' : 'Nuevo vehículo' }}</h2>
        <label class="campo">
          Patente
          <input formControlName="patente" autocomplete="off" autocapitalize="characters" />
        </label>
        <label class="campo">
          Descripción (opcional)
          <input formControlName="descripcion" autocomplete="off" />
        </label>
        <label class="campo">
          Vendedor
          <select formControlName="vendedorId">
            <option [ngValue]="null">Sin vendedor</option>
            @for (v of vendedores(); track v.id) {
              <option [ngValue]="v.id">{{ v.nombre }}</option>
            }
          </select>
          <small>El stock queda en el vehículo aunque cambie el vendedor.</small>
        </label>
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
})
export class VehiculoDialogo {
  readonly guardado = output<Vehiculo>();

  private readonly http = inject(HttpClient);
  private readonly dialogo = viewChild.required<ElementRef<HTMLDialogElement>>('dialogo');
  protected readonly form = inject(NonNullableFormBuilder).group({
    patente: ['', [Validators.required, Validators.minLength(6), Validators.maxLength(10)]],
    descripcion: ['', Validators.maxLength(100)],
    vendedorId: [null as number | null],
  });
  protected readonly vehiculo = signal<Vehiculo | null>(null);
  protected readonly vendedores = signal<Vendedor[]>([]);
  protected readonly guardando = signal(false);
  protected readonly error = signal('');

  abrir(vehiculo: Vehiculo | null): void {
    this.vehiculo.set(vehiculo);
    this.error.set('');
    this.form.reset(vehiculo ? { ...vehiculo, descripcion: vehiculo.descripcion ?? '' } : undefined);
    this.dialogo().nativeElement.showModal();
    this.http.get<Vendedor[]>('/api/vendedores').subscribe({
      next: (v) => this.vendedores.set(v),
      error: (e) => this.error.set(mensajeError(e)),
    });
  }

  protected guardar(): void {
    if (this.guardando()) return;
    if (this.form.invalid) {
      this.error.set('Completá una patente válida, por ejemplo AB123CD');
      return;
    }
    const actual = this.vehiculo();
    const datos = this.form.getRawValue();
    this.error.set('');
    this.guardando.set(true);
    (actual
      ? this.http.put<Vehiculo>(`/api/vehiculos/${actual.id}`, datos)
      : this.http.post<Vehiculo>('/api/vehiculos', datos)
    ).subscribe({
      next: (v) => {
        this.guardando.set(false);
        this.dialogo().nativeElement.close();
        this.guardado.emit(v);
      },
      error: (e) => {
        this.guardando.set(false);
        this.error.set(mensajeError(e));
      },
    });
  }
}
