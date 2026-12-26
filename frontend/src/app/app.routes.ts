import { Routes } from '@angular/router';

import { conRol, conSesion, sinSesion } from './core/guards';

export const routes: Routes = [
  {
    path: 'login',
    title: 'Ingresar',
    canActivate: [sinSesion],
    loadComponent: () => import('./auth/login').then((m) => m.Login),
  },
  {
    path: '',
    canActivate: [conSesion],
    loadComponent: () => import('./compartido/marco').then((m) => m.Marco),
    children: [
      {
        path: '',
        pathMatch: 'full',
        title: 'Inicio',
        loadComponent: () => import('./compartido/inicio').then((m) => m.Inicio),
      },
      {
        path: 'usuarios',
        title: 'Usuarios',
        canActivate: [conRol('ADMIN')],
        loadComponent: () => import('./admin/usuarios').then((m) => m.Usuarios),
      },
    ],
  },
  { path: '**', redirectTo: '' },
];
