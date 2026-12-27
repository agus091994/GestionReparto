import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { Subject } from 'rxjs';

import { Sesion } from '../core/sesion';
import { TiempoReal } from '../core/tiempo-real';
import { Marco } from './marco';

describe('Marco', () => {
  let canales: Record<string, Subject<unknown>>;
  const abrir = async (admin: boolean) => {
    canales = {};
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: Sesion, useValue: { esAdmin: signal(admin), usuario: signal({ nombre: 'Ana Gómez', rol: admin ? 'ADMIN' : 'VENDEDOR' }) } },
        { provide: TiempoReal, useValue: { conectado: signal(true), escuchar: (c: string) => (canales[c] = new Subject()) } },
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
    red.expectOne('/api/transferencias/avisos').flush({ cantidad: 2 });
    canales['/topic/admin/alertas'].next({ nuevas: [{ id: 9, vendedor: 'Beto', producto: 'Soda', stock: 10, cantidad: 13 }] });
    red.expectOne('/api/alertas/pendientes').flush({ cantidad: 1 });
    await fixture.whenStable();
    const html: HTMLElement = fixture.nativeElement;
    expect(html.querySelector('[role=status]')!.textContent).toContain('Beto vendió 13 de Soda y figuraban 10');
    expect(html.querySelector('[role=status] a')!.getAttribute('href')).toBe('/alertas/9');
    expect(html.querySelector('nav a[href="/alertas"] .cuenta')!.textContent).toContain('1');
    expect(html.querySelector('.menu .cuenta')!.textContent).toContain('3');
  });

  it('despliega de a un menú y lo cierra con Escape', async () => {
    const fixture = await abrir(true);
    const html: HTMLElement = fixture.nativeElement;
    expect(html.querySelector('.avatar')!.textContent).toBe('AG');
    const abiertos = async () => {
      await fixture.whenStable();
      return [...html.querySelectorAll('.opciones.abierto')].map((e) => e.id);
    };
    html.querySelector<HTMLElement>('.mas')!.click();
    expect(await abiertos()).toEqual(['mas']);
    html.querySelector<HTMLElement>('.usuario button')!.click();
    expect(await abiertos()).toEqual(['cuenta']);
    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }));
    expect(await abiertos()).toEqual([]);
  });

  it('al vendedor le avisa los pases que recibe, y no escucha alertas', async () => {
    const fixture = await abrir(false);
    TestBed.inject(HttpTestingController).expectNone('/api/alertas/pendientes');
    expect(fixture.nativeElement.textContent).not.toContain('Alertas');
    expect(Object.keys(canales)).toEqual(['/user/queue/transferencias']);
    const red = TestBed.inject(HttpTestingController);
    red.expectOne('/api/transferencias/avisos').flush({ cantidad: 0 });
    canales['/user/queue/transferencias'].next({ texto: 'Beto te quiere pasar a Kiosco' });
    red.expectOne('/api/transferencias/avisos').flush({ cantidad: 1 });
    await fixture.whenStable();
    expect(fixture.nativeElement.querySelector('[role=status]').textContent).toContain('Beto te quiere pasar a Kiosco');
    // Sin texto solo actualiza la cantidad
    canales['/user/queue/transferencias'].next({ texto: null });
    red.expectOne('/api/transferencias/avisos').flush({ cantidad: 0 });
    await fixture.whenStable();
    expect(fixture.nativeElement.querySelector('.cuenta')).toBeNull();
  });
});
