import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';

import { authInterceptor } from './auth.interceptor';
import { conRol, conSesion } from './guards';
import { Sesion } from './sesion';

const usuario = { id: 1, nombre: 'Beto', email: 'b@t.com', rol: 'VENDEDOR', activo: true };
const vencido = { status: 401, statusText: 'Unauthorized' };

describe('sesión', () => {
  let http: HttpClient;
  let red: HttpTestingController;
  let sesion: Sesion;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting(),
      ],
    });
    http = TestBed.inject(HttpClient);
    red = TestBed.inject(HttpTestingController);
    sesion = TestBed.inject(Sesion);
    sesion.ingresar('b@t.com', 'x').subscribe();
    red.expectOne('/api/auth/login').flush({ accessToken: 'viejo', usuario });
  });

  afterEach(() => red.verify());

  it('renueva una sola vez para varios pedidos vencidos y los repite', () => {
    const respuestas: unknown[] = [];
    http.get('/api/a').subscribe((r) => respuestas.push(r));
    http.get('/api/b').subscribe((r) => respuestas.push(r));
    const a = red.expectOne('/api/a');
    expect(a.request.headers.get('Authorization')).toBe('Bearer viejo');
    a.flush(null, vencido);
    red.expectOne('/api/b').flush(null, vencido);
    red.expectOne('/api/auth/refresh').flush({ accessToken: 'nuevo', usuario });
    for (const url of ['/api/a', '/api/b']) {
      const repetido = red.expectOne(url);
      expect(repetido.request.headers.get('Authorization')).toBe('Bearer nuevo');
      repetido.flush('ok');
    }
    expect(respuestas).toEqual(['ok', 'ok']);
  });

  it('si el servidor rechaza la renovación, vuelve al login', () => {
    const navegar = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
    http.get('/api/a').subscribe({ error: () => undefined });
    red.expectOne('/api/a').flush(null, vencido);
    red.expectOne('/api/auth/refresh').flush(null, vencido);
    expect(sesion.usuario()).toBeNull();
    expect(navegar).toHaveBeenCalledWith('/login');
  });

  it('un corte de conexión al renovar no cierra la sesión', () => {
    http.get('/api/a').subscribe({ error: () => undefined });
    red.expectOne('/api/a').flush(null, vencido);
    red.expectOne('/api/auth/refresh').error(new ProgressEvent('error'));
    expect(sesion.usuario()?.nombre).toBe('Beto');
  });

  it('los guards respetan sesión y rol', () => {
    const correr = (g: typeof conSesion) =>
      TestBed.runInInjectionContext(() => g({} as never, {} as never));
    expect(correr(conSesion)).toBe(true);
    expect(correr(conRol('VENDEDOR'))).toBe(true);
    expect(String(correr(conRol('ADMIN')))).toBe('/');
    sesion.olvidar();
    expect(String(correr(conSesion))).toBe('/login');
  });
});
