import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { Subject } from 'rxjs';

import { AlertasCambio } from '../core/modelos';
import { Sesion } from '../core/sesion';
import { TiempoReal } from '../core/tiempo-real';
import { Marco } from './marco';

describe('Marco', () => {
  const canal = new Subject<AlertasCambio | null>();
  const abrir = async (admin: boolean) => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: Sesion, useValue: { esAdmin: signal(admin) } },
        { provide: TiempoReal, useValue: { escuchar: () => canal } },
      ],
    });
    const fixture = TestBed.createComponent(Marco);
    await fixture.whenStable();
    return fixture;
  };

  it('avisa al admin en vivo y actualiza la cantidad de pendientes', async () => {
    const fixture = await abrir(true);
    const red = TestBed.inject(HttpTestingController);
    red.expectOne('/api/alertas/pendientes').flush({ cantidad: 0 });
    canal.next({ nuevas: [{ id: 9, vendedor: 'Beto', producto: 'Soda', stock: 10, cantidad: 13 }] });
    red.expectOne('/api/alertas/pendientes').flush({ cantidad: 1 });
    await fixture.whenStable();
    const html: HTMLElement = fixture.nativeElement;
    expect(html.querySelector('[role=status]')!.textContent).toContain('Beto vendió 13 de Soda y figuraban 10');
    expect(html.querySelector('[role=status] a')!.getAttribute('href')).toBe('/alertas/9');
    expect(html.querySelector('nav .cuenta')!.textContent).toContain('1');
  });

  it('el vendedor no escucha ni ve alertas', async () => {
    const fixture = await abrir(false);
    TestBed.inject(HttpTestingController).expectNone('/api/alertas/pendientes');
    expect(fixture.nativeElement.textContent).not.toContain('Alertas');
  });
});
