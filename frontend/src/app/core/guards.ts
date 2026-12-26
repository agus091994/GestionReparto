import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';

import { Rol } from './modelos';
import { Sesion } from './sesion';

export const conSesion: CanActivateFn = () =>
  inject(Sesion).usuario() ? true : inject(Router).parseUrl('/login');

export const sinSesion: CanActivateFn = () =>
  inject(Sesion).usuario() ? inject(Router).parseUrl('/') : true;

/** Solo ordena la navegación: el permiso real lo valida el backend. */
export const conRol =
  (rol: Rol): CanActivateFn =>
  () =>
    inject(Sesion).usuario()?.rol === rol ? true : inject(Router).parseUrl('/');
