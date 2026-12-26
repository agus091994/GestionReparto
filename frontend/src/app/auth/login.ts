import { Component, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';

import { mensajeError } from '../core/errores';
import { Sesion } from '../core/sesion';

@Component({
  selector: 'app-login',
  imports: [ReactiveFormsModule],
  template: `
    <main>
      <h1>Gestión de Reparto</h1>
      <form class="formulario" [formGroup]="form" (ngSubmit)="ingresar()">
        <label class="campo">
          Email
          <input type="email" formControlName="email" autocomplete="username" inputmode="email" />
        </label>
        <label class="campo">
          Contraseña
          <input type="password" formControlName="password" autocomplete="current-password" />
        </label>
        @if (error()) {
          <p class="aviso-error" role="alert">{{ error() }}</p>
        }
        <button class="boton" [disabled]="enviando()">
          {{ enviando() ? 'Ingresando…' : 'Ingresar' }}
        </button>
      </form>
    </main>
  `,
  styles: `
    main {
      display: grid;
      align-content: center;
      gap: 1.75rem;
      min-height: 100dvh;
      width: min(100%, 26rem);
      margin: auto;
      padding: 1.5rem;
    }
    h1 { font-size: 1.9rem; color: var(--primario); }
  `,
})
export class Login {
  private readonly sesion = inject(Sesion);
  private readonly router = inject(Router);

  protected readonly form = inject(NonNullableFormBuilder).group({
    email: ['', Validators.required],
    password: ['', Validators.required],
  });
  protected readonly error = signal('');
  protected readonly enviando = signal(false);

  protected ingresar(): void {
    if (this.enviando()) return;
    if (this.form.invalid) {
      this.error.set('Completá el email y la contraseña');
      return;
    }
    const { email, password } = this.form.getRawValue();
    this.error.set('');
    this.enviando.set(true);
    this.sesion.ingresar(email, password).subscribe({
      next: () => this.router.navigateByUrl('/'),
      error: (e) => {
        this.error.set(mensajeError(e));
        this.enviando.set(false);
      },
    });
  }
}
