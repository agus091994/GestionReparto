import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { hoy } from '../core/fechas';
import { Parada } from '../core/modelos';
import { Sesion } from '../core/sesion';
import { comoLlegar, tramos } from './google-maps';
import { RutaDelDia } from './ruta';

const parada = (id: number, cambios: Partial<Parada> = {}): Parada => ({
  pedidoId: id, estado: 'PENDIENTE', fechaEntrega: hoy(), total: 10, clienteId: id, cliente: 'Cliente ' + id,
  direccion: 'Calle Ñ 1', telefono: '5491155551234', notas: null, latitud: -34.6, longitud: -58 - id / 100, ventaId: null,
  ...cambios,
});

describe('enlaces de Google Maps', () => {
  it('parte el recorrido cada 10 paradas y saltea las que no tienen ubicación', () => {
    const lista = Array.from({ length: 13 }, (_, i) => parada(i + 1, i === 4 ? { latitud: null, longitud: null } : {}));
    const [uno, dos, ...resto] = tramos(lista);
    expect(resto).toEqual([]);
    const url = new URL(uno);
    expect(url.searchParams.get('waypoints')!.split('|').length).toBe(9);
    expect(url.searchParams.get('waypoints')!.split('|')[0]).toBe('-34.6,-58.01');
    expect(url.searchParams.get('destination')).toBe('-34.6,-58.11');
    expect(url.searchParams.has('origin')).toBe(false);
    expect(new URL(dos).searchParams.get('waypoints')).toBe('-34.6,-58.12');
    expect(tramos([parada(1)])[0]).not.toContain('waypoints');
  });

  it('varios pedidos seguidos en el mismo lugar cuentan una vez', () => {
    const url = new URL(tramos([parada(1), parada(1), parada(1), parada(2)])[0]);
    expect(url.searchParams.get('waypoints')).toBe('-34.6,-58.01');
  });

  it('sin ubicación busca la dirección', () => {
    expect(new URL(comoLlegar(parada(1, { latitud: null, longitud: null }))).searchParams.get('destination')).toBe('Calle Ñ 1');
  });
});

describe('RutaDelDia', () => {
  let fixture: ComponentFixture<RutaDelDia>;
  let red: HttpTestingController;
  let html: HTMLElement;
  const boton = (texto: string) =>
    Array.from(html.querySelectorAll('button')).find((b) => (b.getAttribute('aria-label') ?? b.textContent)!.includes(texto))!;

  const abrir = async (admin: boolean) => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: Sesion, useValue: { esAdmin: signal(admin) } },
      ],
    });
    fixture = TestBed.createComponent(RutaDelDia);
    red = TestBed.inject(HttpTestingController);
    html = fixture.nativeElement;
    await fixture.whenStable();
  };
  // Sin coordenadas, para no montar el mapa
  const s = { latitud: null, longitud: null };

  it('reordena solo lo pendiente y avisa si no se guardó', async () => {
    await abrir(false);
    const inicial = {
      fecha: hoy(),
      paradas: [parada(9, { ...s, estado: 'ENTREGADO', ventaId: 3 }), parada(1, s), parada(2, s)],
      disponibles: [parada(5, s)],
    };
    red.expectOne((r) => r.url === '/api/rutas').flush(inicial);
    await fixture.whenStable();
    expect(html.textContent).toContain('1 de 3 entregadas');
    expect(boton('Subir a Cliente 1').disabled).toBe(true);
    boton('Subir a Cliente 2').click();
    const put = red.expectOne('/api/rutas');
    expect(put.request.body).toEqual({ fecha: hoy(), pedidoIds: [2, 1], ordenar: false });
    put.error(new ProgressEvent('error'));
    await fixture.whenStable();
    expect(html.querySelector('[role=alert]')!.textContent).toContain('No hay conexión');
    expect(html.querySelectorAll('ol li')[1].textContent).toContain('Cliente 1');
    boton('Agregar a Cliente 5').click();
    expect(red.expectOne('/api/rutas').request.body.pedidoIds).toEqual([1, 2, 5]);
  });

  it('el admin elige vendedor y no puede modificar', async () => {
    await abrir(true);
    red.expectOne('/api/vendedores').flush([{ id: 7, nombre: 'Beto' }]);
    red.expectNone((r) => r.url === '/api/rutas');
    fixture.componentInstance['vendedor'].set('7');
    await fixture.whenStable();
    const pedido = red.expectOne((r) => r.url === '/api/rutas');
    expect(pedido.request.params.get('vendedor')).toBe('7');
    pedido.flush({ fecha: hoy(), paradas: [parada(1, s), parada(2, s)], disponibles: [parada(3, s)] });
    await fixture.whenStable();
    expect(html.querySelectorAll('section button').length).toBe(0);
    expect(html.textContent).not.toContain('Entregar');
  });
});
