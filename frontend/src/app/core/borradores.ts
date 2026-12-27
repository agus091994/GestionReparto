import { HttpErrorResponse } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';

import { Sesion } from './sesion';

/**
 * Guarda en el equipo una operación enviada cuyo resultado no se conoce, junto con su clave de idempotencia.
 * Sobrevive a cerrar el navegador, y al reintentar no se duplica.
 */
@Injectable({ providedIn: 'root' })
export class Borradores {
  private readonly sesion = inject(Sesion);

  leer<T>(nombre: string): T | null {
    try {
      return JSON.parse(localStorage.getItem(this.clave(nombre)) ?? 'null') as T | null;
    } catch {
      return null;
    }
  }

  guardar(nombre: string, datos: unknown): void {
    try {
      localStorage.setItem(this.clave(nombre), JSON.stringify(datos));
    } catch {
      // Sin espacio o en modo privado: los datos siguen en la pantalla
    }
  }

  borrar(nombre: string): void {
    localStorage.removeItem(this.clave(nombre));
  }

  /** Si el servidor la rechazó, no quedó registrada. Sin respuesta o con un error suyo, no se sabe. */
  borrarSiFueRechazada(nombre: string, error: unknown): void {
    if (error instanceof HttpErrorResponse && error.status >= 400 && error.status < 500 && error.status !== 401) {
      this.borrar(nombre);
    }
  }

  private clave(nombre: string): string {
    return `borrador:${this.sesion.usuario()?.id}:${nombre}`;
  }
}
