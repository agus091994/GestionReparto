import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { Sesion } from '../core/sesion';
import { ClienteForm } from './cliente-form';

describe('ClienteForm', () => {
  async function crear(tocar: number[]) {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: Sesion, useValue: { esAdmin: signal(false) } },
      ],
    });
    const fixture = TestBed.createComponent(ClienteForm);
    await fixture.whenStable();
    fixture.componentInstance['form'].patchValue({ nombre: 'Kiosco', telefono: '5491155551234', direccion: 'Calle 1' });
    const html: HTMLElement = fixture.nativeElement;
    for (const n of tocar) {
      html.querySelectorAll<HTMLButtonElement>('app-selector-dias button')[n - 1].click();
      await fixture.whenStable();
    }
    html.querySelector<HTMLFormElement>('form')!.dispatchEvent(new Event('submit'));
    return TestBed.inject(HttpTestingController).expectOne('/api/clientes').request.body;
  }

  it('manda los días elegidos al crear', async () => {
    expect((await crear([1, 4, 5, 4])).dias).toEqual([1, 5]);
  });

  it('se puede crear sin elegir días', async () => {
    expect((await crear([])).dias).toEqual([]);
  });
});
