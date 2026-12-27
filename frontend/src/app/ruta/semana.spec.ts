import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { Sesion } from '../core/sesion';
import { Semana } from './semana';

describe('Semana', () => {
  it('guarda cada día al tocarlo y filtra por día', async () => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: Sesion, useValue: { esAdmin: signal(false) } },
      ],
    });
    const fixture = TestBed.createComponent(Semana);
    const red = TestBed.inject(HttpTestingController);
    const html: HTMLElement = fixture.nativeElement;
    await fixture.whenStable();
    const kiosco = { clienteId: 1, cliente: 'Kiosco', direccion: 'Calle 1', dias: [1] };
    red.expectOne('/api/rutas/dias').flush([kiosco, { clienteId: 2, cliente: 'Bar', direccion: 'Calle 2', dias: [] }]);
    await fixture.whenStable();
    const dia = (n: number) => html.querySelectorAll<HTMLButtonElement>('li button')[n - 1];
    expect(dia(1).getAttribute('aria-pressed')).toBe('true');
    dia(4).click();
    const put = red.expectOne('/api/rutas/dias/1');
    expect(put.request.body).toEqual({ dias: [1, 4] });
    put.flush({ ...kiosco, dias: [1, 4] });
    await fixture.whenStable();
    expect(dia(4).getAttribute('aria-pressed')).toBe('true');
    fixture.componentInstance['filtro'].set('4');
    await fixture.whenStable();
    expect(html.querySelectorAll('li').length).toBe(1);
    expect(html.textContent).toContain('Sin días (1)');
  });
});
