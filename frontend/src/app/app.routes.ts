import { inject } from '@angular/core';
import { Routes } from '@angular/router';

import { conRol, conSesion, sinSesion } from './core/guards';
import { Sesion } from './core/sesion';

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
        title: 'Panel',
        canMatch: [() => inject(Sesion).esAdmin()],
        loadComponent: () => import('./panel/panel').then((m) => m.PanelEnVivo),
      },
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
        path: 'pedidos',
        title: 'Pedidos',
        loadComponent: () => import('./pedidos/pedidos').then((m) => m.Pedidos),
      },
      {
        path: 'pedidos/nuevo',
        title: 'Nuevo pedido',
        loadComponent: () => import('./pedidos/pedido-form').then((m) => m.PedidoForm),
      },
      {
        path: 'pedidos/:id',
        title: 'Pedido',
        loadComponent: () => import('./pedidos/pedido-ficha').then((m) => m.PedidoFicha),
      },
      {
        path: 'pedidos/:id/editar',
        title: 'Editar pedido',
        loadComponent: () => import('./pedidos/pedido-form').then((m) => m.PedidoForm),
      },
      {
        path: 'ruta',
        title: 'Ruta',
        loadComponent: () => import('./ruta/ruta').then((m) => m.RutaDelDia),
      },
      {
        path: 'dias-visita',
        title: 'Días de visita',
        loadComponent: () => import('./ruta/semana').then((m) => m.Semana),
      },
      {
        path: 'ventas',
        title: 'Ventas',
        loadComponent: () => import('./ventas/ventas').then((m) => m.Ventas),
      },
      {
        path: 'ventas/nueva',
        title: 'Nueva venta',
        canActivate: [conRol('VENDEDOR')],
        loadComponent: () => import('./ventas/venta-form').then((m) => m.VentaForm),
      },
      {
        path: 'ventas/:id',
        title: 'Boleta',
        loadComponent: () => import('./ventas/venta-ficha').then((m) => m.VentaFicha),
      },
      {
        path: 'cobros',
        title: 'Cobros',
        loadComponent: () => import('./cuenta/cobros').then((m) => m.Cobros),
      },
      {
        path: 'deudores',
        title: 'Deudores',
        loadComponent: () => import('./cuenta/deudores').then((m) => m.Deudores),
      },
      {
        path: 'transferencias',
        title: 'Transferencias',
        loadComponent: () => import('./transferencias/transferencias').then((m) => m.Transferencias),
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
        path: 'alertas',
        title: 'Alertas de stock',
        canActivate: [conRol('ADMIN')],
        loadComponent: () => import('./alertas/alertas').then((m) => m.Alertas),
      },
      {
        path: 'alertas/reporte',
        title: 'Diferencias de stock',
        canActivate: [conRol('ADMIN')],
        loadComponent: () => import('./alertas/reporte').then((m) => m.Reporte),
      },
      {
        path: 'alertas/:id',
        title: 'Alerta de stock',
        canActivate: [conRol('ADMIN')],
        loadComponent: () => import('./alertas/alerta-ficha').then((m) => m.AlertaFicha),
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
