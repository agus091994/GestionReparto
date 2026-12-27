import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';

import { Cliente } from '../core/modelos';
import { Sesion } from '../core/sesion';
import { TransferirDialogo } from './transferir-dialogo';

const cliente = (id: number, vendedorId: number) => ({ id, nombre: 'Cliente ' + id, vendedorId }) as Cliente;

describe('TransferirDialogo', () => {
  let fixture: ComponentFixture<TransferirDialogo>;
  let red: HttpTestingController;
  let html: HTMLElement;

  const abrir = async (admin: boolean, clientes: Cliente[]) => {
    HTMLDialogElement.prototype.showModal ??= function () {};
    HTMLDialogElement.prototype.close ??= function () {};
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: Sesion, useValue: { esAdmin: signal(admin) } },
      ],
    });
    fixture = TestBed.createComponent(TransferirDialogo);
    red = TestBed.inject(HttpTestingController);
    html = fixture.nativeElement;
    await fixture.whenStable();
    fixture.componentInstance.abrir(clientes);
    red.expectOne('/api/vendedores').flush([{ id: 10, nombre: 'Beto' }, { id: 20, nombre: 'Caro' }]);
    await fixture.whenStable();
  };
  const enviar = () => html.querySelector('form')!.dispatchEvent(new Event('submit'));

  it('el admin pasa varios, sin repetir los que ya son del destino', async () => {
    await abrir(true, [cliente(1, 10), cliente(2, 20), cliente(3, 10)]);
    enviar();
    expect(fixture.componentInstance['error']()).toContain('Elegí');
    fixture.componentInstance['vendedor'].set(20);
    enviar();
    const pedido = red.expectOne('/api/transferencias/directa');
    expect(pedido.request.body).toEqual({ clienteIds: [1, 3], vendedorId: 20, motivo: null });
    const clave = pedido.request.headers.get('Idempotency-Key');
    pedido.error(new ProgressEvent('error'));
    enviar();
    expect(red.expectOne('/api/transferencias/directa').request.headers.get('Idempotency-Key')).toBe(clave);
  });

  it('el vendedor pide, y no se ofrece a sí mismo', async () => {
    await abrir(false, [cliente(1, 10)]);
    expect(Array.from(html.querySelectorAll('option'), (o) => o.textContent)).toEqual(['Elegí un vendedor', 'Caro']);
    fixture.componentInstance['vendedor'].set(20);
    enviar();
    expect(red.expectOne('/api/transferencias').request.body).toEqual({ clienteId: 1, vendedorId: 20, motivo: null });
  });
});
