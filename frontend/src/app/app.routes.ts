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
        path: 'clientes',
        title: 'Clientes',
        loadComponent: () => import('./clientes/clientes').then((m) => m.Clientes),
      },
      {
        path: 'clientes/nuevo',
        title: 'Nuevo cliente',
        loadComponent: () => import('./clientes/cliente-form').then((m) => m.ClienteForm),
      },
      {
        path: 'clientes/:id',
        title: 'Cliente',
        loadComponent: () => import('./clientes/cliente-ficha').then((m) => m.ClienteFicha),
      },
      {
        path: 'clientes/:id/editar',
        title: 'Editar cliente',
        loadComponent: () => import('./clientes/cliente-form').then((m) => m.ClienteForm),
      },
      {
        path: 'productos',
        title: 'Productos',
        loadComponent: () => import('./productos/productos').then((m) => m.Productos),
      },
      {
        path: 'vehiculos',
        title: 'Vehículos',
        canActivate: [conRol('ADMIN')],
        loadComponent: () => import('./vehiculos/vehiculos').then((m) => m.Vehiculos),
      },
      {
        path: 'vehiculos/:id',
        title: 'Vehículo',
        canActivate: [conRol('ADMIN')],
        loadComponent: () => import('./vehiculos/vehiculo-ficha').then((m) => m.VehiculoFicha),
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
