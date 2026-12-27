import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { NEVER } from 'rxjs';

import { TiempoReal } from '../core/tiempo-real';
import { AlertaFicha } from './alerta-ficha';

const alerta = (id: number, cambios = {}) => ({
  id, fecha: '2026-12-27T12:00:00Z', ventaId: 7, clienteId: 1, cliente: 'Kiosco', vendedor: 'Beto', vehiculoId: 3,
  vehiculo: 'AB123CD', productoId: 5, producto: 'Soda ' + id, stockPrevio: 10, cantidad: 13, diferencia: -3, motivo: null,
  stockActual: -3, causa: null, nota: null, resueltaEn: null, resueltaPor: null, ajuste: null, ...cambios,
});

describe('AlertaFicha', () => {
  let fixture: ComponentFixture<AlertaFicha>;
  let red: HttpTestingController;
  let html: HTMLElement;

  const responder = async (id: number, cambios = {}) => {
    red.expectOne(`/api/alertas/${id}`).flush(alerta(id, cambios));
    await fixture.whenStable();
    red
      .match((r) => r.url === '/api/vehiculos/3/movimientos' && r.params.get('producto') === '5')
      .filter((r) => !r.cancelled)
      .forEach((r) => r.flush({ items: [], hayMas: false }));
    await fixture.whenStable();
  };
  const escribir = async (selector: string, valor: string, evento = 'input') => {
    const campo = html.querySelector<HTMLInputElement>(selector)!;
    campo.value = valor;
    campo.dispatchEvent(new Event(evento));
    await fixture.whenStable();
  };
  const enviar = async () => {
    html.querySelector('form')!.dispatchEvent(new Event('submit'));
    await fixture.whenStable();
  };

  beforeEach(async () => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: TiempoReal, useValue: { escuchar: () => NEVER } },
      ],
    });
    fixture = TestBed.createComponent(AlertaFicha);
    fixture.componentRef.setInput('id', '1');
    red = TestBed.inject(HttpTestingController);
    html = fixture.nativeElement;
    await fixture.whenStable();
    await responder(1);
  });

  afterEach(() => red.verify());

  it('pide la causa, muestra cómo queda el stock y reintenta con la misma clave', async () => {
    await enviar();
    expect(html.textContent).toContain('Elegí la causa');
    await escribir('select', 'OTRA', 'change');
    await escribir('input', '5');
    expect(html.textContent).toContain('pasa de -3 a 2');
    await enviar();
    const primero = red.expectOne('/api/alertas/1/resolver');
    expect(primero.request.body).toEqual({ causa: 'OTRA', nota: null, ajuste: 5 });
    primero.error(new ProgressEvent('error'));
    await enviar();
    const segundo = red.expectOne('/api/alertas/1/resolver');
    expect(segundo.request.headers.get('Idempotency-Key')).toBe(primero.request.headers.get('Idempotency-Key'));
    segundo.flush(alerta(1));
    await responder(1, { causa: 'OTRA', ajuste: 5, resueltaPor: 'Ana' });
    expect(html.querySelector('form')).toBeNull();
    expect(html.textContent).toContain('Ajuste de stock: +5');
  });

  it('al pasar a otra alerta la carga y vacía el formulario', async () => {
    await escribir('input', '5');
    fixture.componentRef.setInput('id', '2');
    await fixture.whenStable();
    await responder(2);
    expect(html.textContent).toContain('Soda 2');
    expect(html.querySelector<HTMLInputElement>('input')!.value).toBe('');
  });
});
