import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { LOCALE_ID } from '@angular/core';
import { registerLocaleData } from '@angular/common';
import esAr from '@angular/common/locales/es-AR';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';

import { aCobrar, sumar, totalDe } from '../core/dinero';
import { VentaForm } from './venta-form';

registerLocaleData(esAr);
const cliente = { id: 4, nombre: 'Almacén', saldo: 5000, activo: true };
const soda = { id: 1, nombre: 'Soda', descripcion: null, precio: 1000, imagen: null, miniatura: null, activo: true };

describe('dinero', () => {
  it('calcula sin errores de decimales y como el backend', () => {
    expect(totalDe([{ precio: 0.1, cantidad: 3 }, { precio: 19.99, cantidad: 100 }])).toBe(1999.3);
    expect(sumar(5000, 10000, -12000)).toBe(3000);
    expect(aCobrar(10000, 5000, true)).toBe(15000);
    expect(aCobrar(10000, 5000, false)).toBe(10000);
    expect(aCobrar(1000, -700.5, false)).toBe(299.5);
    expect(aCobrar(1000, -1500, true)).toBe(0);
  });
});

describe('VentaForm', () => {
  let red: HttpTestingController;
  let navegar: ReturnType<typeof vi.spyOn>;

  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: LOCALE_ID, useValue: 'es-AR' },
      ],
    });
    red = TestBed.inject(HttpTestingController);
    navegar = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
  });

  afterEach(() => red.verify());

  function responderCarga(): void {
    red.expectOne('/api/clientes/4').flush(cliente);
    red.expectOne('/api/productos').flush([soda]);
    red.expectOne('/api/mi-vehiculo/stock').flush({ patente: 'AB123CD', items: [{ productoId: 1, producto: 'Soda', cantidad: 5 }] });
  }

  function abrir(): ComponentFixture<VentaForm> {
    const fixture = TestBed.createComponent(VentaForm);
    fixture.componentRef.setInput('cliente', '4');
    fixture.detectChanges();
    responderCarga();
    fixture.detectChanges();
    return fixture;
  }

  it('sin stock pide confirmar, y recién entonces manda la confirmación', () => {
    const fixture = abrir();
    const c = fixture.componentInstance;
    c['elegir']({ 1: 10 });
    c['incluirDeuda'].set(true);
    c['pagado'].set(12000);
    expect(c['cobrar']()).toBe(15000);
    expect(c['restante']()).toBe(3000);
    c['guardar']();
    red.expectNone('/api/ventas');
    expect(c['error']()).toContain('efectivo o electrónico');
    c['medio'].set('ELECTRONICO');
    c['guardar']();
    const primero = red.expectOne('/api/ventas');
    expect(primero.request.body.cobro).toMatchObject({ total: 10000, pagado: 12000, medio: 'ELECTRONICO', incluirDeuda: true, confirmarSinStock: false });
    primero.flush(
      { codigo: 'SIN_STOCK', faltantes: [{ productoId: 1, producto: 'Soda', stock: 5, cantidad: 10 }] },
      { status: 409, statusText: 'Conflict' },
    );
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('figuran 5 y vendés 10');
    c['guardar']();
    const segundo = red.expectOne('/api/ventas');
    expect(segundo.request.body.cobro.confirmarSinStock).toBe(true);
    segundo.flush({ id: 9 });
    expect(navegar).toHaveBeenCalledWith(['/ventas', 9], { replaceUrl: true, state: { compartir: true } });

    c['faltantes'].set([{ productoId: 1, producto: 'Soda', stock: 5, cantidad: 10 }]);
    c['elegir']({ 1: 2 });
    expect(c['faltantes']()).toEqual([]);
  });

  it('tras un corte y cerrar la página, recupera la venta con la misma clave', () => {
    const primera = abrir();
    primera.componentInstance['elegir']({ 1: 2 });
    primera.componentInstance['pagado'].set(0);
    primera.componentInstance['guardar']();
    const envio = red.expectOne('/api/ventas');
    const clave = envio.request.headers.get('Idempotency-Key');
    envio.error(new ProgressEvent('error'));
    expect(primera.componentInstance['error']()).toContain('conexión');
    primera.destroy();

    const segunda = abrir();
    expect(segunda.componentInstance['avisoBorrador']()).toBe(true);
    segunda.componentInstance['guardar']();
    const reintento = red.expectOne('/api/ventas');
    expect(reintento.request.headers.get('Idempotency-Key')).toBe(clave);
    expect(reintento.request.body.items).toEqual([{ productoId: 1, cantidad: 2 }]);
    reintento.flush({ id: 9 });
    expect(localStorage.length).toBe(0);
  });

  it('exige productos y monto pagado', () => {
    const c = abrir().componentInstance;
    c['guardar']();
    expect(c['error']()).toContain('producto');
    c['elegir']({ 1: 1 });
    c['guardar']();
    expect(c['error']()).toContain('cuánto pagó');
  });
});
