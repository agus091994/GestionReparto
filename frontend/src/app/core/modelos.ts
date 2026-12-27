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

export type TipoMovimiento = 'CARGA' | 'DESCARGA' | 'VENTA' | 'DEVOLUCION' | 'AJUSTE' | 'ANULACION';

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
  ventaId: number | null;
}

export type CausaAlerta = 'CARGA_MAL_REGISTRADA' | 'VENTA_MAL_CARGADA' | 'DEVOLUCION_SIN_REGISTRAR' | 'OTRA';

export const CAUSAS: Record<CausaAlerta, string> = {
  CARGA_MAL_REGISTRADA: 'Carga mal registrada',
  VENTA_MAL_CARGADA: 'Venta mal cargada',
  DEVOLUCION_SIN_REGISTRAR: 'Devolución sin registrar',
  OTRA: 'Otra',
};

export interface Alerta {
  id: number;
  fecha: string;
  ventaId: number;
  clienteId: number;
  cliente: string;
  vendedor: string;
  vehiculoId: number;
  vehiculo: string;
  productoId: number;
  producto: string;
  stockPrevio: number;
  cantidad: number;
  /** Lo que figuraba menos lo vendido. */
  diferencia: number;
  motivo: string | null;
  stockActual: number;
  causa: CausaAlerta | null;
  nota: string | null;
  resueltaEn: string | null;
  resueltaPor: string | null;
  ajuste: number | null;
}

/** Aviso en vivo. Sin nuevas, solo cambió la cantidad de pendientes. */
export interface AlertasCambio {
  nuevas: { id: number; vendedor: string; producto: string; stock: number; cantidad: number }[];
}

export type EstadoTransferencia = 'PENDIENTE' | 'ACEPTADA' | 'RECHAZADA' | 'CANCELADA';

export interface Transferencia {
  id: number;
  clienteId: number;
  cliente: string;
  deId: number;
  de: string;
  aId: number;
  a: string;
  hechaPor: string;
  motivo: string | null;
  estado: EstadoTransferencia;
  fecha: string;
  resueltaEn: string | null;
  resueltaPor: string | null;
  /** Estos tres, solo mientras está pendiente. */
  direccion: string | null;
  saldo: number | null;
  pedidosPendientes: number | null;
}

export interface Diferencia {
  vendedorId: number;
  vendedor: string;
  productoId: number;
  producto: string;
  alertas: number;
  pendientes: number;
  unidades: number;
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

export interface Parada {
  clienteId: number;
  cliente: string;
  direccion: string;
  telefono: string;
  notas: string | null;
  latitud: number | null;
  longitud: number | null;
  /** Le toca ese día de la semana. Si no, se lo agregó a mano. */
  programada: boolean;
  visitado: boolean;
  /** Se lo dio por visitado sin venta ni cobro. */
  marcada: boolean;
  ventaId: number | null;
  /** Pendientes de entrega hasta ese día. */
  pedidos: { id: number; fechaEntrega: string; total: number }[];
}

/** Un cliente que tocaba visitar y no se visitó. */
export interface Atrasada {
  clienteId: number;
  cliente: string;
  direccion: string;
  fecha: string;
}

export interface Ruta {
  fecha: string;
  /** Primero los visitados, después los que faltan en el orden de visita. */
  paradas: Parada[];
  /** Con pedidos para entregar, pero fuera de la ruta. */
  disponibles: Parada[];
  /** Solo en la ruta de hoy. */
  atrasadas: Atrasada[];
}

/** dias: 1 es lunes y 7 domingo. */
export interface DiasCliente {
  clienteId: number;
  cliente: string;
  direccion: string;
  dias: number[];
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
  medio: MedioPago | null;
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

export interface Actividad {
  vendedorId: number;
  vendedor: string;
  ventas: number;
  vendido: number;
  cobrado: number;
  /** Última venta o cobro del día. Null si todavía no visitó a nadie. */
  visita: string | null;
  clienteId: number | null;
  cliente: string | null;
  direccion: string | null;
  latitud: number | null;
  longitud: number | null;
  vehiculo: string | null;
  /** Sin resolver, ahora. */
  alertas: number;
}

export interface Panel {
  fecha: string;
  cantidadVentas: number;
  vendido: number;
  cobrado: number;
  deudaTotal: number;
  clientesConDeuda: number;
  alertasPendientes: number;
  ultimasVentas: VentaResumen[];
  vendedores: Actividad[];
  vehiculos: { id: number; patente: string; descripcion: string | null; vendedor: string | null; items: StockProducto[] }[];
  /** Las últimas sin resolver. */
  alertas: Alerta[];
  transferencias: Transferencia[];
  control: ControlDia;
}

/** ELECTRONICO: transferencia, QR o tarjeta. */
export type MedioPago = 'EFECTIVO' | 'ELECTRONICO';

export interface ControlDia {
  fecha: string;
  ventas: number;
  vendido: number;
  cobrado: number;
  efectivo: number;
  electronico: number;
  /** De antes de que se registrara el medio. */
  sinIndicar: number;
}

export interface Pago {
  id: number;
  fecha: string;
  clienteId: number;
  cliente: string;
  vendedor: string;
  ventaId: number | null;
  importe: number;
  medio: MedioPago | null;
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
