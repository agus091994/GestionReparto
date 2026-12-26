export type Rol = 'ADMIN' | 'VENDEDOR';

export interface Usuario {
  id: number;
  nombre: string;
  email: string;
  rol: Rol;
  activo: boolean;
}

export interface DatosUsuario {
  nombre: string;
  email: string;
  password: string | null;
  rol: Rol;
}

export interface Vendedor {
  id: number;
  nombre: string;
}

export interface Pagina<T> {
  items: T[];
  hayMas: boolean;
}

export interface Cliente {
  id: number;
  nombre: string;
  telefono: string;
  direccion: string;
  latitud: number | null;
  longitud: number | null;
  notas: string | null;
  vendedorId: number;
  vendedor: string;
  /** Positivo: debe. Negativo: saldo a favor. */
  saldo: number;
  activo: boolean;
}

export interface Producto {
  id: number;
  nombre: string;
  descripcion: string | null;
  precio: number;
  imagen: string | null;
  miniatura: string | null;
  activo: boolean;
}

export interface CambioPrecio {
  anterior: number;
  nuevo: number;
  usuario: string;
  fecha: string;
}

export interface Vehiculo {
  id: number;
  patente: string;
  descripcion: string | null;
  vendedorId: number | null;
  vendedor: string | null;
  activo: boolean;
  unidades: number;
  productosEnNegativo: number;
}

export interface StockProducto {
  productoId: number;
  producto: string;
  cantidad: number;
}

export interface MiStock {
  /** Null si el vendedor no tiene vehículo. */
  patente: string | null;
  items: StockProducto[];
}

export type TipoMovimiento = 'CARGA' | 'DESCARGA' | 'VENTA' | 'DEVOLUCION' | 'AJUSTE';

export interface MovimientoStock {
  id: number;
  tipo: TipoMovimiento;
  productoId: number;
  producto: string;
  cantidad: number;
  stockResultante: number;
  usuario: string;
  motivo: string | null;
  fecha: string;
}
