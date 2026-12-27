import { inject, Injectable, signal } from '@angular/core';
import { Client } from '@stomp/stompjs';
import { filter, Observable, shareReplay, switchMap } from 'rxjs';

import { Sesion } from './sesion';

/** Una sola conexión compartida, abierta mientras alguna pantalla escuche. */
@Injectable({ providedIn: 'root' })
export class TiempoReal {
  private readonly sesion = inject(Sesion);

  private readonly enLinea = signal(false);
  readonly conectado = this.enLinea.asReadonly();

  /** Emite el cliente en cada conexión, también al reconectar. */
  private readonly conexion = new Observable<Client>((salida) => {
    const cliente = new Client({
      brokerURL: `${location.protocol === 'https:' ? 'wss' : 'ws'}://${location.host}/ws`,
      reconnectDelay: 5000,
      beforeConnect: async () => {
        const token = await this.sesion.tokenVigente().catch(() => this.sesion.token);
        cliente.connectHeaders = { Authorization: `Bearer ${token}` };
      },
      onConnect: () => {
        this.enLinea.set(true);
        salida.next(cliente);
      },
      onWebSocketClose: () => this.enLinea.set(false),
    });
    cliente.activate();
    return () => {
      this.enLinea.set(false);
      void cliente.deactivate();
    };
  }).pipe(shareReplay({ bufferSize: 1, refCount: true }));

  /**
   * Emite null al conectar y al reconectar, para que la pantalla recargue lo que se pudo perder,
   * y después cada mensaje.
   */
  escuchar<T>(destino: string): Observable<T | null> {
    return this.conexion.pipe(
      filter((cliente) => cliente.connected),
      switchMap(
        (cliente) =>
          new Observable<T | null>((salida) => {
            const suscripcion = cliente.subscribe(destino, (m) => salida.next(JSON.parse(m.body) as T));
            salida.next(null);
            return () => {
              if (cliente.connected) suscripcion.unsubscribe();
            };
          }),
      ),
    );
  }
}
