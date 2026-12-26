import { HttpClient } from '@angular/common/http';
import { Component, ElementRef, inject, signal, viewChild } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';

import { mensajeError } from '../core/errores';
import { DatosUsuario, Rol, Usuario } from '../core/modelos';
import { Sesion } from '../core/sesion';

@Component({
  selector: 'app-usuarios',
  imports: [ReactiveFormsModule],
  template: `
    <div class="titulo">
      <h1>Usuarios</h1>
      <button type="button" class="boton" (click)="abrir(null)">Nuevo usuario</button>
    </div>

    @if (error()) {
      <p class="aviso-error" role="alert">{{ error() }}</p>
    }
    @if (cargando()) {
      <p class="suave">Cargando…</p>
    }

    <ul>
      @for (u of usuarios(); track u.id) {
        <li [class.inactivo]="!u.activo">
          <div class="datos">
            <strong>{{ u.nombre }}</strong>
            <span class="suave">{{ u.email }}</span>
            <span class="suave">
              {{ u.rol === 'ADMIN' ? 'Administrador' : 'Vendedor' }}{{ u.activo ? '' : ', inactivo' }}
            </span>
          </div>
          <div class="acciones">
            <button type="button" class="boton secundario" (click)="abrir(u)">Editar</button>
            @if (u.id !== sesion.usuario()?.id) {
              <button type="button" class="boton secundario" (click)="cambiarEstado(u)">
                {{ u.activo ? 'Desactivar' : 'Activar' }}
              </button>
            }
          </div>
        </li>
      }
    </ul>

    <dialog #dialogo aria-labelledby="titulo-dialogo">
      <form class="formulario" [formGroup]="form" (ngSubmit)="guardar()">
        <h2 id="titulo-dialogo">{{ editando() ? 'Editar usuario' : 'Nuevo usuario' }}</h2>
        <label class="campo">
          Nombre
          <input formControlName="nombre" autocomplete="off" />
        </label>
        <label class="campo">
          Email
          <input type="email" formControlName="email" autocomplete="off" />
        </label>
        <label class="campo">
          Contraseña
          <input type="password" formControlName="password" autocomplete="new-password" />
          <small>
            Mínimo 8 caracteres.{{ editando() ? ' Dejala vacía para no cambiarla.' : '' }}
          </small>
        </label>
        <label class="campo">
          Rol
          <select formControlName="rol">
            <option value="VENDEDOR">Vendedor</option>
            <option value="ADMIN">Administrador</option>
          </select>
        </label>
        @if (errorForm()) {
          <p class="aviso-error" role="alert">{{ errorForm() }}</p>
        }
        <div class="acciones">
          <button class="boton" [disabled]="guardando()">
            {{ guardando() ? 'Guardando…' : 'Guardar' }}
          </button>
          <button type="button" class="boton secundario" (click)="dialogo.close()">Cancelar</button>
        </div>
      </form>
    </dialog>
  `,
  styles: `
    :host { display: grid; gap: 1.25rem; }
    .titulo { display: flex; flex-wrap: wrap; justify-content: space-between; align-items: center; gap: .75rem; }
    ul { margin: 0; padding: 0; list-style: none; background: var(--panel); border: 1px solid var(--linea); border-radius: var(--radio); }
    li { display: flex; flex-wrap: wrap; justify-content: space-between; align-items: center; gap: .75rem; padding: .9rem 1rem; }
    li + li { border-top: 1px solid var(--linea); }
    .inactivo .datos { opacity: .7; }
    .datos { display: grid; min-width: 0; overflow-wrap: anywhere; }
    .acciones { display: flex; flex-wrap: wrap; gap: .5rem; }
    dialog { width: min(100% - 2rem, 28rem); padding: 1.25rem; border: 0; border-radius: var(--radio); color: inherit; }
    dialog::backdrop { background: rgb(20 39 46 / .55); }
  `,
})
export class Usuarios {
  private readonly http = inject(HttpClient);
  protected readonly sesion = inject(Sesion);
  private readonly dialogo = viewChild.required<ElementRef<HTMLDialogElement>>('dialogo');

  protected readonly usuarios = signal<Usuario[]>([]);
  protected readonly cargando = signal(true);
  protected readonly error = signal('');
  protected readonly errorForm = signal('');
  protected readonly guardando = signal(false);
  protected readonly editando = signal<Usuario | null>(null);

  protected readonly form = inject(NonNullableFormBuilder).group({
    nombre: ['', [Validators.required, Validators.maxLength(100)]],
    email: ['', [Validators.required, Validators.email]],
    password: ['', [Validators.minLength(8), Validators.maxLength(72)]],
    rol: ['VENDEDOR' as Rol],
  });

  constructor() {
    this.cargar();
  }

  protected abrir(usuario: Usuario | null): void {
    this.editando.set(usuario);
    this.errorForm.set('');
    this.form.reset(
      usuario ? { nombre: usuario.nombre, email: usuario.email, rol: usuario.rol } : undefined,
    );
    this.dialogo().nativeElement.showModal();
  }

  protected guardar(): void {
    if (this.guardando()) return;
    const usuario = this.editando();
    const valores = this.form.getRawValue();
    if (this.form.invalid || (!usuario && !valores.password)) {
      this.errorForm.set('Completá el nombre, un email válido y una contraseña de 8 caracteres o más');
      return;
    }
    const datos: DatosUsuario = { ...valores, password: valores.password || null };
    const pedido = usuario
      ? this.http.put<Usuario>(`/api/usuarios/${usuario.id}`, datos)
      : this.http.post<Usuario>('/api/usuarios', datos);
    this.errorForm.set('');
    this.guardando.set(true);
    pedido.subscribe({
      next: () => {
        this.guardando.set(false);
        this.dialogo().nativeElement.close();
        this.cargar();
      },
      error: (e) => {
        this.guardando.set(false);
        this.errorForm.set(mensajeError(e));
      },
    });
  }

  protected cambiarEstado(usuario: Usuario): void {
    const accion = usuario.activo ? 'Se va a cerrar su sesión y no va a poder ingresar.' : 'Va a poder ingresar de nuevo.';
    if (!confirm(`${usuario.nombre}: ${accion} ¿Continuar?`)) return;
    this.http
      .patch<Usuario>(`/api/usuarios/${usuario.id}/estado`, { activo: !usuario.activo })
      .subscribe({ next: () => this.cargar(), error: (e) => this.error.set(mensajeError(e)) });
  }

  private cargar(): void {
    this.http.get<Usuario[]>('/api/usuarios').subscribe({
      next: (lista) => {
        this.usuarios.set(lista);
        this.error.set('');
        this.cargando.set(false);
      },
      error: (e) => {
        this.error.set(mensajeError(e));
        this.cargando.set(false);
      },
    });
  }
}
