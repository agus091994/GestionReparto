package com.gestionreparto.venta;

import com.gestionreparto.alerta.AlertaService;
import com.gestionreparto.cliente.ClienteService;
import com.gestionreparto.comun.Fechas;
import com.gestionreparto.comun.Pagina;
import com.gestionreparto.comun.Texto;
import com.gestionreparto.comun.errores.NegocioException;
import com.gestionreparto.comun.idempotencia.Idempotencia;
import com.gestionreparto.comun.seguridad.UsuarioActual;
import com.gestionreparto.cuenta.CuentaDtos.MedioPago;
import com.gestionreparto.cuenta.CuentaDtos.TipoCuenta;
import com.gestionreparto.cuenta.CuentaService;
import com.gestionreparto.producto.Producto;
import com.gestionreparto.producto.ProductoRepository;
import com.gestionreparto.vehiculo.StockService;
import com.gestionreparto.vehiculo.StockService.Origen;
import com.gestionreparto.vehiculo.TipoMovimiento;
import com.gestionreparto.vehiculo.Vehiculo;
import com.gestionreparto.vehiculo.VehiculoRepository;
import com.gestionreparto.vehiculo.VehiculoDtos.StockRespuesta;
import com.gestionreparto.venta.VentaDtos.*;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Venta, stock, pago y deuda van en una misma transacción. Los bloqueos se toman siempre en el mismo orden:
 * venta, alertas, pedido, cliente, vehículo y stock.
 */
@Service
@Transactional
public class VentaService {

    private static final int POR_PAGINA = 50;

    private final JdbcClient jdbc;
    private final ClienteService clientes;
    private final ProductoRepository productos;
    private final VehiculoRepository vehiculos;
    private final StockService stock;
    private final CuentaService cuenta;
    private final AlertaService alertas;
    private final Idempotencia idempotencia;
    private final Fechas fechas;

    public VentaService(JdbcClient jdbc, ClienteService clientes, ProductoRepository productos,
                        VehiculoRepository vehiculos, StockService stock, CuentaService cuenta,
                        AlertaService alertas, Idempotencia idempotencia, Fechas fechas) {
        this.jdbc = jdbc;
        this.clientes = clientes;
        this.productos = productos;
        this.vehiculos = vehiculos;
        this.stock = stock;
        this.cuenta = cuenta;
        this.alertas = alertas;
        this.idempotencia = idempotencia;
        this.fechas = fechas;
    }

    public Boleta vender(DatosVenta datos, UUID clave, UsuarioActual actual) {
        var id = idempotencia.ejecutar(actual.id(), clave, "venta", datos.sinUbicacion(),
                () -> registrar(datos.clienteId(), null, lineas(datos.items(), Map.of()), datos.cobro(), actual));
        return ver(id, actual);
    }

    /** Si viene de un pedido, tiene que llegar ya bloqueado. */
    @Transactional(propagation = Propagation.MANDATORY)
    public Long registrar(Long clienteId, Long pedidoId, List<Linea> lineas, Cobro cobro, UsuarioActual actual) {
        if (cobro.pagado().signum() > 0 && cobro.medio() == null) {
            throw NegocioException.invalido("Indicá si pagó en efectivo o electrónico");
        }
        var saldoAnterior = clientes.bloquearParaOperar(clienteId, actual).getSaldo();
        var vehiculo = vehiculos.retenerDeVendedor(actual.id()).filter(Vehiculo::isActivo)
                .orElseThrow(() -> NegocioException.conflicto(
                        "No tenés un vehículo asignado. Pedíselo al administrador para poder vender"));

        var total = Linea.total(lineas);
        if (total.compareTo(cobro.total()) != 0) {
            throw NegocioException.conflicto("Los precios o el pedido cambiaron. Revisá el nuevo total antes de confirmar")
                    .con("codigo", "TOTAL_CAMBIO");
        }
        if (!cobro.confirmarSinStock()) {
            avisarFaltantes(vehiculo.getId(), lineas);
        }
        boolean debe = saldoAnterior.signum() > 0;
        boolean incluyeDeuda = debe && cobro.incluirDeuda();
        // La deuda se suma solo si el vendedor lo eligió; un saldo a favor se descuenta siempre
        var aCobrar = debe && !incluyeDeuda ? total : total.add(saldoAnterior).max(BigDecimal.ZERO);
        boolean ubicado = cobro.latitud() != null && cobro.longitud() != null;

        var ventaId = jdbc.sql("""
                        INSERT INTO venta (cliente_id, vendedor_id, vehiculo_id, pedido_id, total, saldo_anterior,
                            incluye_deuda, total_a_cobrar, pagado, saldo_posterior, latitud, longitud)
                        VALUES (:cliente, :vendedor, :vehiculo, :pedido, :total, :anterior, :incluye, :cobrar, :pagado,
                            :posterior, :latitud, :longitud) RETURNING id""")
                .param("cliente", clienteId).param("vendedor", actual.id()).param("vehiculo", vehiculo.getId())
                .param("pedido", pedidoId).param("total", total).param("anterior", saldoAnterior)
                .param("incluye", incluyeDeuda).param("cobrar", aCobrar).param("pagado", cobro.pagado())
                .param("posterior", saldoAnterior.add(total).subtract(cobro.pagado()))
                .param("latitud", ubicado ? cobro.latitud() : null).param("longitud", ubicado ? cobro.longitud() : null)
                .query(Long.class).single();

        descontarStock(ventaId, vehiculo.getId(), lineas, cobro, actual);
        cuenta.mover(clienteId, TipoCuenta.VENTA, total, ventaId, null, actual.id());
        if (cobro.pagado().signum() > 0) {
            cuenta.registrarPago(clienteId, ventaId, cobro.pagado(), cobro.medio(), cobro.latitud(),
                    cobro.longitud(), actual.id());
        }
        return ventaId;
    }

    /** Control previo, para no gastar un número de boleta. El definitivo es el de descontarStock. */
    private void avisarFaltantes(Long vehiculoId, List<Linea> lineas) {
        var disponible = stock.stock(vehiculoId).stream()
                .collect(Collectors.toMap(StockRespuesta::productoId, StockRespuesta::cantidad));
        var faltantes = lineas.stream()
                .map(l -> new Faltante(l.productoId(), l.producto(), disponible.getOrDefault(l.productoId(), 0), l.cantidad()))
                .filter(f -> f.stock() < f.cantidad()).toList();
        if (!faltantes.isEmpty()) {
            throw sinStock(faltantes);
        }
    }

    private static NegocioException sinStock(List<Faltante> faltantes) {
        return NegocioException.conflicto("No hay stock suficiente en tu vehículo")
                .con("codigo", "SIN_STOCK").con("faltantes", faltantes);
    }

    private void descontarStock(Long ventaId, Long vehiculoId, List<Linea> lineas, Cobro cobro, UsuarioActual actual) {
        var salidas = new TreeMap<Long, Integer>();
        lineas.forEach(l -> salidas.put(l.productoId(), -l.cantidad()));
        var resultantes = stock.mover(vehiculoId, TipoMovimiento.VENTA, salidas, actual.id(), null, Origen.venta(ventaId));

        var faltantes = new ArrayList<Faltante>();
        for (var l : lineas) {
            int resultante = resultantes.get(l.productoId());
            int previo = resultante + l.cantidad();
            if (resultante < 0) {
                faltantes.add(new Faltante(l.productoId(), l.producto(), previo, l.cantidad()));
            }
            jdbc.sql("""
                            INSERT INTO venta_item (venta_id, producto_id, producto, cantidad, precio, stock_previo)
                            VALUES (?, ?, ?, ?, ?, ?)""")
                    .params(ventaId, l.productoId(), l.producto(), l.cantidad(), l.precio(), previo).update();
        }
        if (faltantes.isEmpty()) {
            return;
        }
        if (!cobro.confirmarSinStock()) {
            // La excepción deshace toda la transacción: no queda nada registrado
            throw sinStock(faltantes);
        }
        jdbc.sql("UPDATE venta SET fuera_de_stock = TRUE, motivo_sin_stock = ? WHERE id = ?")
                .params(Texto.oNulo(cobro.motivoSinStock()), ventaId).update();
        alertas.generar(ventaId);
    }

    /** Deshace la venta completa: devuelve el stock, saca la deuda y el pago, y deja el pedido pendiente otra vez. */
    public Boleta anular(Long id, String motivo, UsuarioActual admin) {
        record Fila(Long clienteId, Long vehiculoId, Long pedidoId, BigDecimal total, boolean anulada) {
        }
        var venta = jdbc.sql("""
                        SELECT cliente_id, vehiculo_id, pedido_id, total, anulada_en IS NOT NULL AS anulada
                        FROM venta WHERE id = ? FOR UPDATE""")
                .param(id).query(Fila.class).optional().orElseThrow(VentaService::noExiste);
        if (venta.anulada()) {
            throw NegocioException.conflicto("La venta ya está anulada");
        }
        alertas.cerrarPorAnulacion(id, admin.id());
        if (venta.pedidoId() != null) {
            jdbc.sql("UPDATE pedido SET estado = 'PENDIENTE', entregado_por = NULL WHERE id = ?")
                    .param(venta.pedidoId()).update();
        }
        clientes.bloquearParaOperar(venta.clienteId(), admin);
        if (!vehiculos.retener(venta.vehiculoId()).orElseThrow().isActivo()) {
            throw NegocioException.conflicto("El vehículo de la venta está inactivo: activalo para devolverle el stock");
        }
        var entradas = items(id).stream()
                .collect(Collectors.toMap(Linea::productoId, Linea::cantidad, Integer::sum, TreeMap::new));
        stock.mover(venta.vehiculoId(), TipoMovimiento.ANULACION, entradas, admin.id(), motivo, Origen.venta(id));
        cuenta.mover(venta.clienteId(), TipoCuenta.ANULACION_VENTA, venta.total().negate(), id, null, admin.id());
        cuenta.anularPagoDeVenta(id, motivo, admin.id());
        jdbc.sql("UPDATE venta SET anulada_en = now(), anulada_por = ?, motivo_anulacion = ? WHERE id = ?")
                .params(admin.id(), motivo.strip(), id).update();
        return ver(id, admin);
    }

    /** La ve quien la hizo y quien tiene hoy al cliente, que recibe su historial al transferirse. */
    @Transactional(readOnly = true)
    public Boleta ver(Long id, UsuarioActual actual) {
        var datos = jdbc.sql("""
                        SELECT v.id, v.fecha, v.cliente_id, c.nombre AS cliente, c.telefono, u.nombre AS vendedor,
                               ve.patente AS vehiculo, v.pedido_id, v.total, v.saldo_anterior, v.incluye_deuda,
                               v.total_a_cobrar, v.pagado, v.saldo_posterior, v.fuera_de_stock, v.motivo_sin_stock,
                               v.latitud, v.longitud, v.anulada_en, a.nombre AS anulada_por, v.motivo_anulacion, p.medio
                        FROM venta v
                        JOIN cliente c ON c.id = v.cliente_id
                        JOIN usuario u ON u.id = v.vendedor_id
                        JOIN vehiculo ve ON ve.id = v.vehiculo_id
                        LEFT JOIN usuario a ON a.id = v.anulada_por
                        LEFT JOIN pago p ON p.venta_id = v.id
                        WHERE v.id = :id
                          AND (CAST(:usuario AS BIGINT) IS NULL OR v.vendedor_id = :usuario OR c.vendedor_id = :usuario)""")
                .param("id", id).param("usuario", actual.esAdmin() ? null : actual.id())
                .query(VentaService::boleta).optional().orElseThrow(VentaService::noExiste);
        return new Boleta(datos, items(id));
    }

    @Transactional(readOnly = true)
    public Pagina<VentaResumen> listar(Long vendedorId, LocalDate desde, LocalDate hasta, int pagina, UsuarioActual actual) {
        return Pagina.recortar(jdbc.sql("""
                        SELECT v.id, v.fecha, v.cliente_id, c.nombre AS cliente, u.nombre AS vendedor, v.total, v.pagado,
                               v.fuera_de_stock, v.anulada_en
                        FROM venta v JOIN cliente c ON c.id = v.cliente_id JOIN usuario u ON u.id = v.vendedor_id
                        WHERE (CAST(:vendedor AS BIGINT) IS NULL OR v.vendedor_id = :vendedor)
                          AND (CAST(:desde AS TIMESTAMPTZ) IS NULL OR v.fecha >= :desde)
                          AND (CAST(:hasta AS TIMESTAMPTZ) IS NULL OR v.fecha < :hasta)
                        ORDER BY v.id DESC LIMIT :limite OFFSET :salto""")
                .param("vendedor", actual.esAdmin() ? vendedorId : actual.id())
                .param("desde", fechas.inicio(desde)).param("hasta", fechas.fin(hasta))
                .param("limite", POR_PAGINA + 1).param("salto", (long) Math.max(pagina, 0) * POR_PAGINA)
                .query(VentaResumen.class).list(), POR_PAGINA);
    }

    /**
     * Arma los renglones con el precio de hoy, salvo los que ya tenían uno acordado en un pedido. Esos se
     * aceptan aunque el producto se haya desactivado después.
     */
    @Transactional(readOnly = true)
    public List<Linea> lineas(List<Item> items, Map<Long, Linea> acordadas) {
        var ids = new HashSet<Long>();
        for (var item : items) {
            if (!ids.add(item.productoId())) {
                throw NegocioException.invalido("Hay un producto repetido");
            }
        }
        var catalogo = productos.findAllById(ids).stream().collect(Collectors.toMap(Producto::getId, Function.identity()));
        return items.stream().map(item -> {
            var acordada = acordadas.get(item.productoId());
            if (acordada != null) {
                return new Linea(item.productoId(), acordada.producto(), item.cantidad(), acordada.precio());
            }
            var producto = catalogo.get(item.productoId());
            if (producto == null || !producto.isActivo()) {
                throw NegocioException.conflicto("Uno de los productos ya no está disponible");
            }
            return new Linea(producto.getId(), producto.getNombre(), item.cantidad(), producto.getPrecio());
        }).toList();
    }

    private List<Linea> items(Long ventaId) {
        return jdbc.sql("SELECT producto_id, producto, cantidad, precio FROM venta_item WHERE venta_id = ? ORDER BY producto")
                .param(ventaId).query(Linea.class).list();
    }

    private static DatosBoleta boleta(ResultSet rs, int fila) throws SQLException {
        return new DatosBoleta(rs.getLong("id"), rs.getObject("fecha", OffsetDateTime.class),
                rs.getLong("cliente_id"), rs.getString("cliente"), rs.getString("telefono"), rs.getString("vendedor"),
                rs.getString("vehiculo"), rs.getObject("pedido_id", Long.class), rs.getBigDecimal("total"),
                rs.getBigDecimal("saldo_anterior"), rs.getBoolean("incluye_deuda"), rs.getBigDecimal("total_a_cobrar"),
                rs.getBigDecimal("pagado"),
                rs.getString("medio") == null ? null : MedioPago.valueOf(rs.getString("medio")), rs.getBigDecimal("saldo_posterior"), rs.getBoolean("fuera_de_stock"),
                rs.getString("motivo_sin_stock"), rs.getBigDecimal("latitud"), rs.getBigDecimal("longitud"),
                rs.getObject("anulada_en", OffsetDateTime.class), rs.getString("anulada_por"),
                rs.getString("motivo_anulacion"));
    }

    private static NegocioException noExiste() {
        return NegocioException.noEncontrado("La venta no existe");
    }
}
