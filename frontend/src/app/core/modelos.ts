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

export interface Linea {
  productoId: number;
  producto: string;
  cantidad: number;
  precio: number;
}

export type EstadoPedido = 'PENDIENTE' | 'ENTREGADO' | 'CANCELADO';

export interface PedidoResumen {
  id: number;
  creadoEn: string;
  /** Día sin hora, AAAA-MM-DD. */
  fechaEntrega: string;
  estado: EstadoPedido;
  total: number;
  clienteId: number;
  cliente: string;
  direccion: string;
  telefono: string;
  creadoPor: string;
  entregadoPor: string | null;
  ventaId: number | null;
}

export interface Pedido extends PedidoResumen {
  items: Linea[];
}

export interface VentaResumen {
  id: number;
  fecha: string;
  clienteId: number;
  cliente: string;
  vendedor: string;
  total: number;
  pagado: number;
  fueraDeStock: boolean;
  anuladaEn: string | null;
}

export interface Boleta extends VentaResumen {
  telefono: string;
  vehiculo: string;
  pedidoId: number | null;
  saldoAnterior: number;
  incluyeDeuda: boolean;
  totalACobrar: number;
  saldoPosterior: number;
  motivoSinStock: string | null;
  latitud: number | null;
  longitud: number | null;
  anuladaPor: string | null;
  motivoAnulacion: string | null;
  items: Linea[];
}

export interface Faltante {
  productoId: number;
  producto: string;
  stock: number;
  cantidad: number;
}

export interface Pago {
  id: number;
  fecha: string;
  clienteId: number;
  cliente: string;
  vendedor: string;
  ventaId: number | null;
  importe: number;
  anuladoEn: string | null;
  motivoAnulacion: string | null;
}

export interface MovimientoCuenta {
  id: number;
  fecha: string;
  tipo: 'VENTA' | 'PAGO' | 'ANULACION_VENTA' | 'ANULACION_PAGO';
  importe: number;
  saldoResultante: number;
  ventaId: number | null;
  pagoId: number | null;
  usuario: string;
}

export interface Historial {
  tipo: 'PEDIDO' | 'VENTA' | 'PAGO';
  id: number;
  fecha: string;
  importe: number;
  pagado: number | null;
  vendedor: string;
  estado: EstadoPedido | 'ANULADO' | null;
}

export interface Deudores {
  total: number;
  clientes: { id: number; nombre: string; telefono: string; vendedor: string; saldo: number }[];
}
