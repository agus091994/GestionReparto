import { DatePipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Component, effect, inject, input, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { auditTime } from 'rxjs';

import { Saldo } from '../compartido/saldo';
import { mensajeError } from '../core/errores';
import { Listado } from '../core/listado';
import { EstadoTransferencia, Transferencia } from '../core/modelos';
import { Sesion } from '../core/sesion';
import { TiempoReal } from '../core/tiempo-real';

const ESTADOS: Record<EstadoTransferencia, string> = {
  PENDIENTE: 'Esperando respuesta',
  ACEPTADA: 'Transferido',
  RECHAZADA: 'No aceptado',
  CANCELADA: 'Cancelado',
};

@Component({
  selector: 'app-transferencias',
  imports: [DatePipe, RouterLink, Saldo],
  template: `
    <h1>Transferencias de clientes</h1>
    @if (cliente()) {
      <p class="suave">Mostrando un solo cliente. <a routerLink="/transferencias">Ver todas</a></p>
    }
    @if (error() || lista.error()) {
      <p class="aviso-error" role="alert">{{ error() || lista.error() }}</p>
    }
    <ul class="lista">
      @for (t of lista.items(); track t.id) {
        <li [class.recibida]="recibida(t)">
          <div class="titulo">
            @if (sesion.esAdmin() || tieneAcceso(t)) {
              <a [routerLink]="['/clientes', t.clienteId]"><strong>{{ t.cliente }}</strong></a>
            } @else {
              <strong>{{ t.cliente }}</strong>
            }
            <span [class.debe]="t.estado === 'RECHAZADA'" [class.a-favor]="t.estado === 'ACEPTADA'">{{ estados[t.estado] }}</span>
          </div>
          <span>De {{ t.de }} a {{ t.a }}</span>
          <span class="suave">Hecha por {{ t.hechaPor }}, {{ t.fecha | date: 'dd/MM/yyyy HH:mm' }}</span>
          @if (t.motivo) {
            <span class="suave">Motivo: {{ t.motivo }}</span>
          }
          @if (recibida(t)) {
            <span>{{ t.direccion }}</span>
            <span>
              <app-saldo [valor]="t.saldo!" />{{ t.pedidosPendientes ? '. Pedidos pendientes: ' + t.pedidosPendientes : '' }}
            </span>
            <div class="acciones">
              <button type="button" class="boton" [disabled]="guardando()" (click)="hacer(t, 'aceptar')">Aceptar</button>
              <button type="button" class="boton secundario" [disabled]="guardando()" (click)="hacer(t, 'rechazar')">No aceptar</button>
            </div>
          } @else if (t.estado === 'PENDIENTE') {
            <div class="acciones">
              <button type="button" class="boton secundario" [disabled]="guardando()" (click)="hacer(t, 'cancelar')">Cancelar pase</button>
            </div>
          }
        </li>
      } @empty {
        <li class="suave">{{ lista.cargando() ? 'Cargando…' : 'Todavía no hay transferencias.' }}</li>
      }
    </ul>
    @if (lista.hayMas()) {
      <button type="button" class="boton secundario" [disabled]="lista.cargando()" (click)="lista.verMas()">Ver más</button>
    }
  `,
  styles: `
    :host { display: grid; gap: 1.25rem; }
    li { display: grid; gap: .15rem; padding: .9rem 1rem; overflow-wrap: anywhere; }
    .titulo { display: flex; justify-content: space-between; gap: 1rem; }
    .recibida { background: var(--amarillo-suave); }
    .acciones { margin-top: .5rem; }
    a { color: var(--primario); }
  `,
})
export class Transferencias {
  /** Desde la ficha de un cliente: solo las suyas. */
  readonly cliente = input<string>();

  private readonly http = inject(HttpClient);
  protected readonly sesion = inject(Sesion);
  protected readonly estados = ESTADOS;
  protected readonly guardando = signal(false);
  protected readonly error = signal('');
  protected readonly lista = new Listado<Transferencia>(this.http, () => '/api/transferencias');

  constructor() {
    const admin = this.sesion.esAdmin();
    effect(() => {
      const cliente = this.cliente();
      this.lista.filtrar(cliente ? { cliente } : {});
    });
    // Con un solo cliente a la vista no vio las demás
    effect(() => {
      if (admin && !this.cliente() && !this.lista.cargando() && !this.lista.error()) {
        this.http.post('/api/transferencias/vistas', null).subscribe({ error: () => undefined });
      }
    });
    inject(TiempoReal)
      .escuchar(admin ? '/topic/admin/transferencias' : '/user/queue/transferencias')
      .pipe(auditTime(300), takeUntilDestroyed())
      .subscribe(() => this.lista.filtrar());
  }

  protected recibida(t: Transferencia): boolean {
    return t.estado === 'PENDIENTE' && t.aId === this.sesion.usuario()?.id;
  }

  /** Al vendedor se le enlaza solo un cliente que, por esta transferencia, tiene que seguir siendo suyo. */
  protected tieneAcceso(t: Transferencia): boolean {
    return t.estado === 'ACEPTADA' ? t.aId === this.sesion.usuario()?.id : t.deId === this.sesion.usuario()?.id;
  }

  protected hacer(t: Transferencia, accion: 'aceptar' | 'rechazar' | 'cancelar'): void {
    if (accion !== 'aceptar' && !confirm(accion === 'cancelar' ? `¿Cancelar el pase de ${t.cliente}?` : `¿No aceptar a ${t.cliente}?`)) return;
    this.guardando.set(true);
    this.http.post(`/api/transferencias/${t.id}/${accion}`, null).subscribe({
      next: () => {
        this.guardando.set(false);
        this.error.set('');
        this.lista.filtrar();
      },
      error: (e) => {
        this.guardando.set(false);
        this.error.set(mensajeError(e));
        this.lista.filtrar();
      },
    });
  }
}
