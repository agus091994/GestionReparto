import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { Subject } from 'rxjs';

import { hoy } from '../core/fechas';
import { TiempoReal } from '../core/tiempo-real';
import { PanelEnVivo } from './panel';

const venta = (id: number) => ({
  id, fecha: '2026-12-27T15:00:00Z', clienteId: 1, cliente: 'Cliente ' + id, vendedor: 'Beto', total: 10, pagado: 0,
  fueraDeStock: false, anuladaEn: null,
});
const panel = (ventas: number[]) => ({
  fecha: hoy(), cantidadVentas: ventas.length, vendido: 10 * ventas.length, cobrado: 0, deudaTotal: 0, clientesConDeuda: 0, alertasPendientes: 0,
  control: { fecha: hoy(), ventas: 1, vendido: 10, cobrado: 0, efectivo: 1500, electronico: 700, sinIndicar: 0 },
  ultimasVentas: ventas.map(venta),
  vendedores: [
    { vendedorId: 1, vendedor: 'Beto', ventas: 1, vendido: 10, cobrado: 0, visita: '2026-12-27T15:00:00Z', clienteId: 1, cliente: 'Kiosco', direccion: 'Calle Ñ 1', latitud: -34.6, longitud: -58.4, vehiculo: 'Furgón 02', alertas: 1 },
    { vendedorId: 2, vendedor: 'Caro', ventas: 0, vendido: 0, cobrado: 0, visita: null, clienteId: null, cliente: null, direccion: null, latitud: null, longitud: null, vehiculo: null, alertas: 0 },
  ],
  vehiculos: [{ id: 1, patente: 'AB123CD', descripcion: 'Furgón 02', vendedor: 'Beto', items: [{ productoId: 1, producto: 'Soda', cantidad: -3 }] }],
  alertas: [
    { id: 9, fecha: '2026-12-27T15:00:00Z', cliente: 'Kiosco', vendedor: 'Beto', vehiculoId: 1, vehiculo: 'AB123CD', producto: 'Soda', stockPrevio: 2, cantidad: 5, diferencia: -3, motivo: null },
  ],
  transferencias: [{ id: 3, cliente: 'Bar', de: 'Beto', a: 'Caro', saldo: 4500 }],
});

describe('PanelEnVivo', () => {
  let fixture: ComponentFixture<PanelEnVivo>;
  let red: HttpTestingController;
  let html: HTMLElement;
  let canales: Record<string, Subject<unknown>>;
  const responder = async (ventas: number[]) => {
    const pedido = red.expectOne((r) => r.url === '/api/panel');
    pedido.flush(panel(ventas));
    await fixture.whenStable();
    return pedido.request.params;
  };

  beforeEach(async () => {
    canales = {};
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: TiempoReal, useValue: { conectado: signal(true), escuchar: (c: string) => (canales[c] = new Subject()) } },
      ],
    });
    fixture = TestBed.createComponent(PanelEnVivo);
    red = TestBed.inject(HttpTestingController);
    html = fixture.nativeElement;
    await fixture.whenStable();
    red.expectOne('/api/vendedores').flush([{ id: 1, nombre: 'Beto' }]);
  });

  it('muestra visitas con su lugar y el stock en negativo', async () => {
    expect((await responder([4])).get('fecha')).toBe(hoy());
    expect(html.querySelector('a[href*="google"]')!.getAttribute('href')).toContain('query=-34.6%2C-58.4');
    expect(html.textContent).toContain('Sin visitas');
    expect(html.textContent).toContain('Negativo');
    expect(html.textContent).toContain('Efectivo $1.500 · Electrónico $700');
    expect(html.textContent).toContain('Figuraban 2 u., vendió 5 u. Sin motivo ingresado.');
    expect(html.querySelector('a[href="/alertas/9"]')!.textContent).toContain('Resolver ajuste');
    expect(html.textContent).toContain('(deuda $4.500) a Caro');
    expect(html.querySelectorAll('.nueva').length).toBe(0);
  });

  it('con un aviso en vivo recarga una sola vez y marca la venta nueva', async () => {
    await responder([4]);
    canales['/topic/admin/cuenta'].next({ clienteId: 1 });
    canales['/topic/admin/cuenta'].next({ clienteId: 1 });
    canales['/topic/admin/stock'].next({ vehiculoId: 1 });
    await new Promise((r) => setTimeout(r, 400));
    await responder([5, 4]);
    expect(html.querySelectorAll('.nueva').length).toBe(1);
    expect(html.querySelector('.nueva')!.textContent).toContain('Cliente 5');
  });

  it('filtra por vendedor', async () => {
    await responder([4]);
    fixture.componentInstance['vendedor'].set('1');
    await fixture.whenStable();
    expect((await responder([])).get('vendedor')).toBe('1');
    expect(html.textContent).toContain('No hay ventas este día');
  });
});
