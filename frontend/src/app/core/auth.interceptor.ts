import { HttpErrorResponse, HttpInterceptorFn, HttpRequest } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, switchMap, throwError } from 'rxjs';

import { Sesion } from './sesion';

const SIN_TOKEN = ['/api/auth/login', '/api/auth/refresh', '/api/auth/logout'];

const conToken = (req: HttpRequest<unknown>, token: string | null) =>
  token ? req.clone({ setHeaders: { Authorization: `Bearer ${token}` } }) : req;

/** Agrega el token y, si venció, lo renueva y repite el pedido una sola vez. */
export const authInterceptor: HttpInterceptorFn = (req, next) => {
  if (!req.url.startsWith('/api/') || SIN_TOKEN.includes(req.url)) {
    return next(req);
  }
  const sesion = inject(Sesion);
  const router = inject(Router);

  return next(conToken(req, sesion.token)).pipe(
    catchError((error: HttpErrorResponse) => {
      if (error.status !== 401) {
        return throwError(() => error);
      }
      return sesion.renovar().pipe(
        catchError((fallo: HttpErrorResponse) => {
          // Un corte de conexión no cierra la sesión: solo un rechazo del servidor
          if (fallo.status === 401) {
            sesion.olvidar();
            router.navigateByUrl('/login');
          }
          return throwError(() => fallo);
        }),
        switchMap((token) => next(conToken(req, token))),
      );
    }),
  );
};
