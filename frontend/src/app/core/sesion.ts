import { HttpClient } from '@angular/common/http';
import { computed, inject, Injectable, signal } from '@angular/core';
import { catchError, finalize, firstValueFrom, map, Observable, of, shareReplay, tap } from 'rxjs';

import { Usuario } from './modelos';

interface RespuestaSesion {
  accessToken: string;
  usuario: Usuario;
}

/** Momento de vencimiento del JWT, en milisegundos. */
const venceEn = (token: string): number =>
  JSON.parse(atob(token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/'))).exp * 1000;

/** El access token vive solo en memoria; la sesión se recupera con la cookie httpOnly. */
@Injectable({ providedIn: 'root' })
export class Sesion {
  private readonly http = inject(HttpClient);
  private readonly datos = signal<RespuestaSesion | null>(null);
  private renovacion: Observable<string> | null = null;

  readonly usuario = computed(() => this.datos()?.usuario ?? null);
  readonly esAdmin = computed(() => this.usuario()?.rol === 'ADMIN');

  get token(): string | null {
    return this.datos()?.accessToken ?? null;
  }

  ingresar(email: string, password: string): Observable<RespuestaSesion> {
    return this.http
      .post<RespuestaSesion>('/api/auth/login', { email, password })
      .pipe(tap((r) => this.datos.set(r)));
  }

  restaurar(): Observable<unknown> {
    return this.renovar().pipe(catchError(() => of(null)));
  }

  /** Si varios pedidos fallan a la vez, comparten una única renovación. */
  renovar(): Observable<string> {
    this.renovacion ??= this.http.post<RespuestaSesion>('/api/auth/refresh', null).pipe(
      tap((r) => this.datos.set(r)),
      map((r) => r.accessToken),
      finalize(() => (this.renovacion = null)),
      shareReplay(1),
    );
    return this.renovacion;
  }

  /** Token con al menos medio minuto de vida, para abrir conexiones largas. */
  async tokenVigente(): Promise<string | null> {
    if (this.token && venceEn(this.token) > Date.now() + 30_000) {
      return this.token;
    }
    return firstValueFrom(this.renovar());
  }

  salir(): Observable<void> {
    return this.http.post<void>('/api/auth/logout', null).pipe(tap(() => this.olvidar()));
  }

  olvidar(): void {
    this.datos.set(null);
  }
}
