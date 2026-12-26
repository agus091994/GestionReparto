import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';

import { MovimientoDialogo } from './movimiento-dialogo';

const base = { descripcion: null, precio: 1, imagen: null, miniatura: null };
const URL_MOV = '/api/vehiculos/3/movimientos';

describe('MovimientoDialogo', () => {
  let fixture: ComponentFixture<MovimientoDialogo>;
  let red: HttpTestingController;
  let html: HTMLElement;

  beforeEach(async () => {
    HTMLDialogElement.prototype.showModal ??= function () {};
    HTMLDialogElement.prototype.close ??= function () {};
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    fixture = TestBed.createComponent(MovimientoDialogo);
    fixture.componentRef.setInput('vehiculoId', 3);
    fixture.componentRef.setInput('stock', [{ productoId: 1, producto: 'Soda', cantidad: 5 }]);
    red = TestBed.inject(HttpTestingController);
    html = fixture.nativeElement;
    await fixture.whenStable();
    fixture.componentInstance.abrir();
    red.expectOne('/api/productos').flush([
      { ...base, id: 1, nombre: 'Soda', activo: true },
      { ...base, id: 2, nombre: 'Viejo', activo: false },
    ]);
    await fixture.whenStable();
  });

  afterEach(() => red.verify());

  const escribir = (selector: string, valor: string) => {
    const campo = html.querySelector<HTMLInputElement>(selector)!;
    campo.value = valor;
    campo.dispatchEvent(new Event(campo.tagName === 'SELECT' ? 'change' : 'input'));
  };
  const enviar = () => html.querySelector('form')!.dispatchEvent(new Event('submit'));

  it('oculta los inactivos sin stock y muestra cómo queda', async () => {
    expect(html.querySelectorAll('li input').length).toBe(1);
    escribir('#cant-1', '10');
    await fixture.whenStable();
    expect(html.querySelector('li')!.textContent).toContain('quedan 15');
    escribir('select', 'DESCARGA');
    escribir('#cant-1', '4');
    await fixture.whenStable();
    expect(html.querySelector('li')!.textContent).toContain('quedan 1');
  });

  it('al reintentar manda la misma clave, y otra en un movimiento nuevo', () => {
    escribir('#cant-1', '10');
    enviar();
    const primero = red.expectOne(URL_MOV);
    expect(primero.request.body).toEqual({ tipo: 'CARGA', items: [{ productoId: 1, cantidad: 10 }], motivo: null });
    const clave = primero.request.headers.get('Idempotency-Key');
    primero.error(new ProgressEvent('error'));
    enviar();
    const segundo = red.expectOne(URL_MOV);
    expect(segundo.request.headers.get('Idempotency-Key')).toBe(clave);
    segundo.flush([]);

    fixture.componentInstance.abrir();
    red.expectOne('/api/productos').flush([{ ...base, id: 1, nombre: 'Soda', activo: true }]);
    fixture.componentInstance['poner'](1, 1);
    enviar();
    const nuevo = red.expectOne(URL_MOV);
    expect(nuevo.request.headers.get('Idempotency-Key')).not.toBe(clave);
    nuevo.flush([]);
  });

  it('valida antes de enviar', () => {
    enviar();
    expect(fixture.componentInstance['error']()).toContain('al menos un producto');
    escribir('#cant-1', '-2');
    enviar();
    expect(fixture.componentInstance['error']()).toContain('ajuste');
    escribir('select', 'AJUSTE');
    enviar();
    expect(fixture.componentInstance['error']()).toContain('motivo');
  });
});
