import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';

import { ProductoDialogo } from './producto-dialogo';

const soda = { id: 7, nombre: 'Soda', descripcion: null, precio: 1000, imagen: null, miniatura: null, activo: true };

describe('ProductoDialogo', () => {
  let fixture: ComponentFixture<ProductoDialogo>;
  let red: HttpTestingController;
  let html: HTMLElement;

  beforeEach(() => {
    HTMLDialogElement.prototype.showModal ??= function () {};
    HTMLDialogElement.prototype.close ??= function (this: HTMLDialogElement) {
      this.dispatchEvent(new Event('close'));
    };
    URL.createObjectURL ??= () => 'blob:x';
    URL.revokeObjectURL ??= () => undefined;
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    fixture = TestBed.createComponent(ProductoDialogo);
    red = TestBed.inject(HttpTestingController);
    html = fixture.nativeElement;
    fixture.detectChanges();
  });

  afterEach(() => red.verify());

  const escribir = (selector: string, valor: string) => {
    const campo = html.querySelector<HTMLInputElement>(selector)!;
    campo.value = valor;
    campo.dispatchEvent(new Event('input'));
  };
  const enviar = () => html.querySelector('form')!.dispatchEvent(new Event('submit'));

  it('si falla la imagen, reintentar no crea otro producto', () => {
    let avisos = 0;
    fixture.componentInstance.cambio.subscribe(() => avisos++);
    fixture.componentInstance.abrir(null);
    escribir('[formControlName=nombre]', 'Soda');
    escribir('[formControlName=precio]', '1000');
    fixture.componentInstance['elegir'](new File(['x'], 'a.png', { type: 'image/png' }));
    enviar();
    red.expectOne({ method: 'POST', url: '/api/productos' }).flush(soda);
    red.expectOne('/api/productos/7/imagen').error(new ProgressEvent('error'));

    enviar();
    red.expectOne({ method: 'PUT', url: '/api/productos/7' }).flush(soda);
    red.expectOne('/api/productos/7/imagen').flush(soda);
    expect(avisos).toBe(1);
  });

  it('solo manda el precio si cambió', () => {
    fixture.componentInstance.abrir(soda);
    red.expectOne('/api/productos/7/precios').flush([]);
    escribir('[formControlName=precio]', '1200');
    enviar();
    red.expectOne('/api/productos/7').flush(soda);
    const precio = red.expectOne('/api/productos/7/precio');
    expect(precio.request.body).toEqual({ precio: 1200 });
    precio.flush({ ...soda, precio: 1200 });
  });

  it('rechaza archivos que no son imagen o pesan de más', () => {
    fixture.componentInstance.abrir(null);
    fixture.componentInstance['elegir'](new File(['x'], 'a.pdf', { type: 'application/pdf' }));
    fixture.detectChanges();
    expect(html.querySelector('.aviso-error')?.textContent).toContain('5 MB');
  });
});
