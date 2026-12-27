import { HttpClient } from '@angular/common/http';
import { Component, computed, DestroyRef, ElementRef, inject, signal, viewChild } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';

import { mensajeError } from '../core/errores';
import { AlertasCambio } from '../core/modelos';
import { Sesion } from '../core/sesion';
import { TiempoReal } from '../core/tiempo-real';
import { Icono } from './icono';

@Component({
  selector: 'app-marco',
  imports: [Icono, RouterOutlet, RouterLink, RouterLinkActive],
  host: { '(document:click)': 'desplegado.set(null)', '(document:keydown.escape)': 'cerrar()' },
  template: `
    <header>
      <a class="marca" routerLink="/"><span class="logo"><app-icono nombre="camion" /></span>GestionReparto</a>
      @if (abierto()) {
        <div class="fondo" (click)="abierto.set(false)"></div>
      }
      <nav id="menu" aria-label="Principal" [class.abierto]="abierto()" (click)="abierto.set(false)">
        @for (e of enlaces().principales; track e.ruta) {
          <a
            [routerLink]="e.ruta"
            routerLinkActive="activo"
            ariaCurrentWhenActive="page"
            [routerLinkActiveOptions]="{ exact: e.ruta === '/' }"
            >{{ e.texto }}
            @if (cuentas()[e.ruta]; as cantidad) {
              <span class="cuenta">{{ cantidad }}<span class="oculto"> pendientes</span></span>
            }
          </a>
        }
        <div class="desplegable" routerLinkActive="contiene">
          <button type="button" class="mas" aria-controls="mas" [attr.aria-expanded]="desplegado() === 'mas'" (click)="desplegar('mas', $event)">
            Más
            @if (cuentaOtros(); as cantidad) {
              <span class="cuenta">{{ cantidad }}<span class="oculto"> pendientes</span></span>
            }
            <app-icono nombre="flecha" />
          </button>
          <div id="mas" class="opciones" [class.abierto]="desplegado() === 'mas'">
            @for (e of enlaces().otros; track e.ruta) {
              <a [routerLink]="e.ruta" routerLinkActive="activo" ariaCurrentWhenActive="page"
                >{{ e.texto }}
                @if (cuentas()[e.ruta]; as cantidad) {
                  <span class="cuenta">{{ cantidad }}<span class="oculto"> pendientes</span></span>
                }
              </a>
            }
          </div>
        </div>
      </nav>
      <span class="vivo pildora" [class.verde]="conectado()"><span class="texto">{{ conectado() ? 'En vivo · STOMP' : 'Sin conexión' }}</span></span>
      <div class="desplegable usuario">
        <button type="button" aria-controls="cuenta" [attr.aria-expanded]="desplegado() === 'usuario'" (click)="desplegar('usuario', $event)">
          <span class="avatar" aria-hidden="true">{{ iniciales() }}</span>
          <span class="nombre"><strong>{{ usuario()?.nombre }}</strong><small>{{ usuario()?.rol === 'ADMIN' ? 'Admin' : 'Vendedor' }}</small></span>
        </button>
        <div id="cuenta" class="opciones" [class.abierto]="desplegado() === 'usuario'">
          <button type="button" (click)="salir()">Salir</button>
        </div>
      </div>
      <button #botonMenu type="button" class="menu" aria-controls="menu" [attr.aria-expanded]="abierto()" (click)="abierto.set(!abierto())">
        {{ abierto() ? 'Cerrar' : 'Menú' }}
        @if (total() && !abierto()) {
          <span class="cuenta">{{ total() }}<span class="oculto"> avisos pendientes</span></span>
        }
      </button>
    </header>
    @if (error()) {
      <p class="aviso-error" role="alert">{{ error() }}</p>
    }
    <main><router-outlet /></main>
    <div class="avisos" role="status">
      @if (aviso(); as a) {
        <div class="nueva">
          <a [routerLink]="a.ruta" (click)="aviso.set(null)">
            <span>
              <strong>{{ a.titulo }}</strong><br />
              {{ a.texto }}
            </span>
          </a>
          <button type="button" (click)="aviso.set(null)">Cerrar</button>
        </div>
      }
    </div>
  `,
  styles: `
    header {
      position: sticky;
      top: 0;
      z-index: 1000; /* Leaflet usa hasta 1000 dentro de sus mapas */
      display: flex;
      align-items: center;
      gap: .75rem;
      min-height: var(--alto-cabecera);
      padding-inline: max(1.5rem, (100% - 77rem) / 2);
      background: var(--panel);
      border-bottom: 1px solid var(--linea);
    }
    a, button {
      display: inline-flex;
      align-items: center;
      gap: .3rem;
      min-height: 44px;
      padding: 0 .75rem;
      border: 0;
      background: none;
      color: inherit;
      font: inherit;
      text-decoration: none;
      cursor: pointer;
    }
    .marca { gap: .5rem; margin-right: .75rem; padding: 0; font: 600 1.3rem var(--titulos); }
    .logo, .avatar { display: grid; place-items: center; flex: none; background: var(--primario); color: #fff; }
    .logo { width: 36px; height: 36px; border-radius: 8px; font-size: 1rem; }
    nav { display: flex; flex: 1; gap: .25rem; white-space: nowrap; }
    nav a, nav button { min-height: 36px; border-radius: 1.25rem; color: var(--tinta-suave); font-size: .9rem; font-weight: 600; letter-spacing: .01em; }
    nav a:hover, nav button:hover { background: var(--caja); }
    nav a.activo, .contiene > .mas { background: var(--primario-suave); color: var(--primario-oscuro); }
    .desplegable { position: relative; }
    .opciones { display: none; position: absolute; top: calc(100% + .4rem); right: 0; min-width: 11rem; padding: .4rem; background: var(--panel); border: 1px solid var(--linea); border-radius: 12px; box-shadow: 0 6px 20px rgb(27 28 26 / .14); }
    .opciones.abierto { display: grid; gap: .15rem; }
    .opciones > * { min-height: 44px; border-radius: 8px; }
    .opciones > :hover { background: var(--caja); }
    .vivo { display: inline-flex; align-items: center; gap: .5rem; }
    .vivo::before { content: ''; width: 8px; height: 8px; border-radius: 50%; background: currentColor; }
    .usuario { padding-left: .5rem; border-left: 1px solid var(--linea); }
    .usuario > button { gap: .5rem; padding: 0; text-align: left; }
    .avatar { width: 32px; height: 32px; border-radius: 50%; background: #b84a27; font-size: .75rem; font-weight: 600; }
    .nombre { display: grid; max-width: 9rem; line-height: 1.15; }
    .nombre strong { overflow: hidden; font-size: .9rem; font-weight: 600; text-overflow: ellipsis; white-space: nowrap; }
    small { color: var(--tinta-suave); font-size: .75rem; }
    .cuenta { display: inline-grid; place-items: center; min-width: 20px; height: 20px; padding: 0 .3rem; border-radius: 10px; background: #ba1a1a; color: #fff; font-size: .75rem; font-weight: 600; }
    .menu { display: none; font-weight: 600; }
    .fondo { display: none; }
    @media (max-width: 75rem) {
      header { padding-inline: 1rem; }
      .vivo { padding: .4rem; }
      .texto, .nombre { position: absolute; width: 1px; height: 1px; overflow: hidden; clip-path: inset(50%); }
      .usuario { border: 0; padding: 0; }
      .usuario > button { min-width: 44px; justify-content: center; }
    }
    @media (max-width: 64rem) {
      header { gap: .5rem; padding-right: .5rem; }
      .marca { margin-right: auto; }
      .menu { display: inline-flex; border-radius: 1.25rem; }
      .fondo { display: block; position: fixed; inset: var(--alto-cabecera) 0 0; background: rgb(27 28 26 / .45); }
      nav { display: none; position: fixed; inset: var(--alto-cabecera) 0 0 auto; flex-direction: column; width: min(17rem, 80vw); padding: .75rem; overflow-y: auto; overscroll-behavior: contain; background: var(--panel); border-left: 1px solid var(--linea); }
      nav.abierto { display: flex; }
      nav a { flex: none; min-height: 46px; font-size: 1rem; }
      nav .mas { display: none; }
      nav .opciones { display: grid; gap: .25rem; position: static; margin-top: .5rem; padding: .75rem 0 0; border: 0; border-top: 1px solid var(--linea); border-radius: 0; box-shadow: none; }
      nav .opciones > a { min-height: 46px; border-radius: 1.25rem; }
    }
    @media (max-width: 64rem) and (prefers-reduced-motion: no-preference) {
      nav.abierto { animation: entrar .18s ease-out; }
      .fondo { animation: aparecer .18s ease-out; }
      @keyframes entrar { from { transform: translateX(100%); } }
      @keyframes aparecer { from { opacity: 0; } }
    }
    @media (max-width: 40rem) {
      header { gap: .25rem; }
      .marca { font-size: 1rem; }
      .menu { padding: 0 .5rem; }
    }
    .avisos { position: fixed; z-index: 1001; inset: auto 1rem 1rem; display: grid; justify-items: center; pointer-events: none; }
    .nueva { display: flex; width: min(100%, 32rem); border-radius: 12px; background: var(--tinta); color: #fff; box-shadow: 0 4px 16px rgb(27 28 26 / .35); pointer-events: auto; }
    .nueva a { flex: 1; min-width: 0; padding-block: .75rem; overflow-wrap: anywhere; }
    .nueva button { text-decoration: underline; }
    main { width: min(100%, 80rem); margin: auto; padding: 1.75rem 1.5rem 3rem; }
    @media (max-width: 40rem) { main { padding: 1.25rem 1rem 3rem; } }
  `,
})
export class Marco {
  private readonly sesion = inject(Sesion);
  private readonly router = inject(Router);
  private readonly http = inject(HttpClient);
  private readonly tiempoReal = inject(TiempoReal);
  private readonly destruir = inject(DestroyRef);

  private readonly botonMenu = viewChild.required<ElementRef<HTMLButtonElement>>('botonMenu');
  protected readonly error = signal('');
  protected readonly abierto = signal(false);
  /** Avisos sin atender, por enlace del menú. */
  protected readonly cuentas = signal<Record<string, number>>({});
  protected readonly total = computed(() => Object.values(this.cuentas()).reduce((a, b) => a + b, 0));
  protected readonly aviso = signal<{ titulo: string; texto: string; ruta: string } | null>(null);
  /** Uno solo a la vez. */
  protected readonly desplegado = signal<'mas' | 'usuario' | null>(null);
  protected readonly conectado = this.tiempoReal.conectado;
  protected readonly usuario = this.sesion.usuario;
  protected readonly iniciales = computed(() =>
    (this.usuario()?.nombre ?? '').trim().split(/\s+/).slice(0, 2).map((p) => p.charAt(0).toUpperCase()).join(''),
  );
  protected readonly cuentaOtros = computed(() => this.enlaces().otros.reduce((s, e) => s + (this.cuentas()[e.ruta] ?? 0), 0));
  protected readonly enlaces = computed(() => {
    const cuenta = [
      { ruta: '/dias-visita', texto: 'Días de visita' },
      { ruta: '/cobros', texto: 'Cobros' },
      { ruta: '/deudores', texto: 'Deudores' },
      { ruta: '/transferencias', texto: 'Transferencias' },
    ];
    return this.sesion.esAdmin()
      ? {
          principales: [
            { ruta: '/', texto: 'Panel en vivo' },
            { ruta: '/usuarios', texto: 'Vendedores' },
            { ruta: '/clientes', texto: 'Clientes' },
            { ruta: '/productos', texto: 'Productos' },
            { ruta: '/vehiculos', texto: 'Vehículos' },
            { ruta: '/alertas', texto: 'Alertas' },
          ],
          otros: [
            { ruta: '/pedidos', texto: 'Pedidos' },
            { ruta: '/ruta', texto: 'Rutas' },
            { ruta: '/ventas', texto: 'Ventas' },
            ...cuenta,
          ],
        }
      : {
          principales: [
            { ruta: '/', texto: 'Inicio' },
            { ruta: '/clientes', texto: 'Mis clientes' },
            { ruta: '/ruta', texto: 'Mi ruta' },
            { ruta: '/pedidos', texto: 'Pedidos' },
            { ruta: '/ventas', texto: 'Ventas' },
            { ruta: '/productos', texto: 'Productos' },
          ],
          otros: cuenta,
        };
  });

  constructor() {
    const admin = this.sesion.esAdmin();
    if (admin) {
      this.escuchar<AlertasCambio>('/topic/admin/alertas', '/alertas', '/api/alertas/pendientes', ({ nuevas: [n] }) =>
        n
          ? {
              titulo: 'Venta fuera de stock',
              texto: `${n.vendedor} vendió ${n.cantidad} de ${n.producto} y figuraban ${n.stock}`,
              ruta: `/alertas/${n.id}`,
            }
          : null,
      );
    }
    this.escuchar<{ texto: string | null }>(
      admin ? '/topic/admin/transferencias' : '/user/queue/transferencias',
      '/transferencias',
      '/api/transferencias/avisos',
      ({ texto }) => (texto ? { titulo: 'Transferencia de clientes', texto, ruta: '/transferencias' } : null),
    );
  }

  /** Muestra cada aviso del canal y mantiene al día la cantidad del menú. */
  private escuchar<T>(
    canal: string,
    ruta: string,
    url: string,
    armar: (mensaje: T) => { titulo: string; texto: string; ruta: string } | null,
  ): void {
    const contar = () =>
      this.http.get<{ cantidad: number }>(url).subscribe({
        next: (r) => this.cuentas.update((c) => ({ ...c, [ruta]: r.cantidad })),
        error: () => undefined,
      });
    // También al abrir, por si el canal en vivo no conecta
    contar();
    this.tiempoReal
      .escuchar<T>(canal)
      .pipe(takeUntilDestroyed(this.destruir))
      .subscribe((mensaje) => {
        const aviso = mensaje && armar(mensaje);
        if (aviso) this.aviso.set(aviso);
        contar();
      });
  }

  protected desplegar(cual: 'mas' | 'usuario', evento: Event): void {
    // El clic no debe llegar al documento, que cierra lo desplegado
    evento.stopPropagation();
    this.desplegado.update((d) => (d === cual ? null : cual));
  }

  protected cerrar(): void {
    if (this.desplegado()) {
      document.activeElement?.closest('.desplegable')?.querySelector('button')?.focus();
      this.desplegado.set(null);
    } else if (this.abierto()) {
      this.abierto.set(false);
      this.botonMenu().nativeElement.focus();
    }
  }

  protected salir(): void {
    this.sesion.salir().subscribe({
      next: () => this.router.navigateByUrl('/login'),
      error: (e) => this.error.set(mensajeError(e)),
    });
  }
}
