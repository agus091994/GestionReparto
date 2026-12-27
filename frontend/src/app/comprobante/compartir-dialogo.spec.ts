import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';

import { Boleta, Pedido } from '../core/modelos';
import { CompartirDialogo, recienConfirmado } from './compartir-dialogo';
import { comoTexto, crearComprobante, enlaceWhatsApp } from './comprobante';
import { ImagenComprobante } from './imagen-comprobante';

const items = [
  { productoId: 1, producto: 'Soda & sifón', cantidad: 10, precio: 1000 },
];
const boleta = {
  id: 7, fecha: new Date(2026, 11, 27, 18, 5).toISOString(), cliente: 'José', telefono: '5491155551234', vendedor: 'Beto',
  items, total: 10000, saldoAnterior: 5000, pagado: 12000, saldoPosterior: 3000,
} as Boleta;
const pedido = {
  id: 3, creadoEn: boleta.fecha, fechaEntrega: '2026-12-31', cliente: 'José', telefono: '5491155551234',
  creadoPor: 'Beto', items, total: 10000,
} as Pedido;

describe('comprobante', () => {
  it('la venta lleva deuda, pago y saldo', () => {
    expect(comoTexto(crearComprobante(boleta, 'Ñandú'))).toBe(
      [
        '*Ñandú*', 'Comprobante N° 7', 'Fecha: 27/12/2026 18:05', 'Cliente: José', 'Vendedor: Beto', '',
        '10 x Soda & sifón ($ 1.000,00): $ 10.000,00', '',
        '*Total: $ 10.000,00*', 'Deuda anterior: $ 5.000,00', 'Monto pagado: $ 12.000,00', 'Saldo restante: $ 3.000,00', '',
        '_Documento no válido como factura_',
      ].join('\n'),
    );
  });

  it('el pedido lleva fecha de entrega y nada de la cuenta', () => {
    const texto = comoTexto(crearComprobante(pedido, 'N'));
    expect(texto).toContain('Pedido N° 3');
    expect(texto).toContain('Entrega: 31/12/2026');
    expect(texto).toContain('Documento no válido como factura');
    expect(texto).not.toMatch(/Deuda|Saldo|pagado/);
  });

  it('nombra el saldo a favor y arma un enlace que conserva los símbolos', () => {
    const c = crearComprobante({ ...boleta, saldoPosterior: -500 }, 'N');
    expect(comoTexto(c)).toContain('Saldo a favor: $ 500,00');
    const url = new URL(enlaceWhatsApp(c));
    expect(url.origin + url.pathname).toBe('https://wa.me/5491155551234');
    expect(url.searchParams.get('text')).toBe(comoTexto(c));
  });
});

describe('CompartirDialogo', () => {
  let fixture: ComponentFixture<CompartirDialogo>;
  let red: HttpTestingController;
  const generar = vi.fn();
  const descargar = vi.fn();

  beforeEach(() => {
    generar.mockReset().mockResolvedValue(new Blob(['x'], { type: 'image/png' }));
    descargar.mockReset();
    HTMLDialogElement.prototype.showModal = () => undefined;
    HTMLAnchorElement.prototype.click = descargar;
    URL.createObjectURL = () => 'blob:x';
    URL.revokeObjectURL = () => undefined;
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), { provide: ImagenComprobante, useValue: { generar } }],
    });
    fixture = TestBed.createComponent(CompartirDialogo);
    document.body.append(fixture.nativeElement);
    red = TestBed.inject(HttpTestingController);
    fixture.detectChanges();
  });

  afterEach(() => {
    Reflect.deleteProperty(navigator, 'canShare');
    Reflect.deleteProperty(navigator, 'share');
    fixture.nativeElement.remove();
  });

  async function abrir(): Promise<void> {
    const abierto = fixture.componentInstance.abrir(boleta, true);
    red.expectOne('/api/negocio').flush({ nombre: 'Ñandú' });
    await abierto;
    fixture.detectChanges();
  }

  function conMenu(share: () => Promise<void>): void {
    Object.assign(navigator, { canShare: () => true, share });
  }

  it('usa el menú del celular, y cancelarlo no descarga nada', async () => {
    const share = vi.fn().mockRejectedValue(new DOMException('', 'AbortError'));
    conMenu(share);
    await abrir();
    expect(fixture.nativeElement.textContent).toContain('Venta guardada');
    expect(fixture.nativeElement.textContent).toContain('Omitir');
    await fixture.componentInstance['compartirImagen']();
    expect(share.mock.calls[0][0].files[0].name).toBe('comprobante-7.png');
    expect(descargar).not.toHaveBeenCalled();
  });

  it('descarga si no se puede compartir', async () => {
    await abrir();
    await fixture.componentInstance['compartirImagen']();
    expect(descargar).toHaveBeenCalledTimes(1);
    conMenu(() => Promise.reject(new DOMException('', 'NotAllowedError')));
    await fixture.componentInstance['compartirImagen']();
    expect(descargar).toHaveBeenCalledTimes(2);
  });

  it('si falla la imagen, queda WhatsApp con el texto', async () => {
    generar.mockRejectedValue(new Error('x'));
    await abrir();
    expect(fixture.nativeElement.querySelector('pre').textContent).toContain('Comprobante N° 7');
    expect(fixture.nativeElement.querySelector('a').href).toContain('https://wa.me/5491155551234');
  });

  it('se abre sola una única vez', () => {
    history.replaceState({ compartir: true, navigationId: 1 }, '');
    expect(recienConfirmado()).toBe(true);
    expect(recienConfirmado()).toBe(false);
  });
});
