package com.gestionreparto.pedido;

import com.gestionreparto.cliente.ClienteService;
import com.gestionreparto.comun.Fechas;
import com.gestionreparto.comun.Pagina;
import com.gestionreparto.comun.errores.NegocioException;
import com.gestionreparto.comun.idempotencia.Idempotencia;
import com.gestionreparto.comun.seguridad.UsuarioActual;
import com.gestionreparto.pedido.PedidoDtos.*;
import com.gestionreparto.venta.Linea;
import com.gestionreparto.venta.VentaDtos.Boleta;
import com.gestionreparto.venta.VentaDtos.Cobro;
import com.gestionreparto.venta.VentaService;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** El pedido guarda el precio acordado y lo respeta al entregarse. No mueve stock ni deuda hasta entonces. */
@Service
@Transactional
public class PedidoService {

    private static final int POR_PAGINA = 50;
    private static final String RESUMEN = """
            SELECT p.id, p.creado_en, p.fecha_entrega, p.estado, p.total, p.cliente_id, c.nombre AS cliente, c.direccion,
                   c.telefono, cr.nombre AS creado_por, en.nombre AS entregado_por, v.id AS venta_id
            FROM pedido p
            JOIN cliente c ON c.id = p.cliente_id
            JOIN usuario cr ON cr.id = p.creado_por
            LEFT JOIN usuario en ON en.id = p.entregado_por
            LEFT JOIN venta v ON v.pedido_id = p.id AND v.anulada_en IS NULL
            """;

    private record Bloqueado(Long clienteId, LocalDate fechaEntrega) {
    }

    private final JdbcClient jdbc;
    private final ClienteService clientes;
    private final VentaService ventas;
    private final Idempotencia idempotencia;
    private final Fechas fechas;

    public PedidoService(JdbcClient jdbc, ClienteService clientes, VentaService ventas, Idempotencia idempotencia,
                         Fechas fechas) {
        this.jdbc = jdbc;
        this.clientes = clientes;
        this.ventas = ventas;
        this.idempotencia = idempotencia;
        this.fechas = fechas;
    }

    public PedidoRespuesta crear(CrearPedido datos, UUID clave, UsuarioActual actual) {
        var id = idempotencia.ejecutar(actual.id(), clave, "pedido", datos, () -> {
            clientes.bloquearParaOperar(datos.clienteId(), actual);
            validarFecha(datos.fechaEntrega());
            var lineas = ventas.lineas(datos.items(), Map.of());
            var nuevo = jdbc.sql("""
                            INSERT INTO pedido (cliente_id, fecha_entrega, total, creado_por)
                            VALUES (?, ?, ?, ?) RETURNING id""")
                    .params(datos.clienteId(), datos.fechaEntrega(), Linea.total(lineas), actual.id())
                    .query(Long.class).single();
            guardarItems(nuevo, lineas);
            return nuevo;
        });
        return ver(id, actual);
    }

    /** Lo que ya estaba conserva su precio; lo que se agrega toma el de hoy. */
    public PedidoRespuesta editar(Long id, EditarPedido datos, UsuarioActual actual) {
        var pedido = bloquearPendiente(id);
        clientes.bloquearParaOperar(pedido.clienteId(), actual);
        if (!datos.fechaEntrega().equals(pedido.fechaEntrega())) {
            validarFecha(datos.fechaEntrega());
        }
        var acordadas = items(id).stream().collect(Collectors.toMap(Linea::productoId, Function.identity()));
        var lineas = ventas.lineas(datos.items(), acordadas);
        jdbc.sql("DELETE FROM pedido_item WHERE pedido_id = ?").param(id).update();
        guardarItems(id, lineas);
        jdbc.sql("UPDATE pedido SET fecha_entrega = ?, total = ? WHERE id = ?")
                .params(datos.fechaEntrega(), Linea.total(lineas), id).update();
        return ver(id, actual);
    }

    public PedidoRespuesta cancelar(Long id, UsuarioActual actual) {
        var pedido = bloquearPendiente(id);
        clientes.buscarVisible(pedido.clienteId(), actual);
        jdbc.sql("UPDATE pedido SET estado = 'CANCELADO' WHERE id = ?").param(id).update();
        return ver(id, actual);
    }

    public Boleta entregar(Long id, Cobro cobro, UUID clave, UsuarioActual actual) {
        var ventaId = idempotencia.ejecutar(actual.id(), clave, "entrega:" + id, cobro.sinUbicacion(), () -> {
            var pedido = bloquearPendiente(id);
            var venta = ventas.registrar(pedido.clienteId(), id, items(id), cobro, actual);
            jdbc.sql("UPDATE pedido SET estado = 'ENTREGADO', entregado_por = ? WHERE id = ?")
                    .params(actual.id(), id).update();
            return venta;
        });
        return ventas.ver(ventaId, actual);
    }

    @Transactional(readOnly = true)
    public PedidoRespuesta ver(Long id, UsuarioActual actual) {
        var datos = jdbc.sql(RESUMEN + "WHERE p.id = :id AND (CAST(:vendedor AS BIGINT) IS NULL OR c.vendedor_id = :vendedor)")
                .param("id", id).param("vendedor", actual.esAdmin() ? null : actual.id())
                .query(PedidoResumen.class).optional().orElseThrow(PedidoService::noExiste);
        return new PedidoRespuesta(datos, items(id));
    }

    /**
     * El vendedor ve los pedidos de sus clientes actuales. El admin filtra por vendedor: los que creó, los que
     * entregó y los pendientes de sus clientes, aunque los haya tomado otro antes de una transferencia.
     */
    @Transactional(readOnly = true)
    public Pagina<PedidoResumen> listar(Long vendedorId, EstadoPedido estado, LocalDate desde, LocalDate hasta,
                                        int pagina, UsuarioActual actual) {
        var orden = estado == EstadoPedido.PENDIENTE ? "p.fecha_entrega, p.id" : "p.fecha_entrega DESC, p.id DESC";
        return Pagina.recortar(jdbc.sql(RESUMEN + """
                        WHERE (CAST(:propio AS BIGINT) IS NULL OR c.vendedor_id = :propio)
                          AND (CAST(:vendedor AS BIGINT) IS NULL OR p.creado_por = :vendedor OR p.entregado_por = :vendedor
                               OR (p.estado = 'PENDIENTE' AND c.vendedor_id = :vendedor))
                          AND (CAST(:estado AS VARCHAR) IS NULL OR p.estado = :estado)
                          AND (CAST(:desde AS DATE) IS NULL OR p.fecha_entrega >= :desde)
                          AND (CAST(:hasta AS DATE) IS NULL OR p.fecha_entrega <= :hasta)
                        ORDER BY\s""" + orden + " LIMIT :limite OFFSET :salto")
                .param("propio", actual.esAdmin() ? null : actual.id())
                .param("vendedor", actual.esAdmin() ? vendedorId : null)
                .param("estado", estado == null ? null : estado.name()).param("desde", desde).param("hasta", hasta)
                .param("limite", POR_PAGINA + 1).param("salto", (long) Math.max(pagina, 0) * POR_PAGINA)
                .query(PedidoResumen.class).list(), POR_PAGINA);
    }

    private Bloqueado bloquearPendiente(Long id) {
        record Fila(Long clienteId, LocalDate fechaEntrega, EstadoPedido estado) {
        }
        var fila = jdbc.sql("SELECT cliente_id, fecha_entrega, estado FROM pedido WHERE id = ? FOR UPDATE")
                .param(id).query(Fila.class).optional().orElseThrow(PedidoService::noExiste);
        if (fila.estado() != EstadoPedido.PENDIENTE) {
            throw NegocioException.conflicto("El pedido ya está " + fila.estado().name().toLowerCase());
        }
        return new Bloqueado(fila.clienteId(), fila.fechaEntrega());
    }

    private void guardarItems(Long pedidoId, List<Linea> lineas) {
        lineas.forEach(l -> jdbc.sql("""
                        INSERT INTO pedido_item (pedido_id, producto_id, producto, cantidad, precio)
                        VALUES (?, ?, ?, ?, ?)""")
                .params(pedidoId, l.productoId(), l.producto(), l.cantidad(), l.precio()).update());
    }

    private List<Linea> items(Long pedidoId) {
        return jdbc.sql("SELECT producto_id, producto, cantidad, precio FROM pedido_item WHERE pedido_id = ? ORDER BY producto")
                .param(pedidoId).query(Linea.class).list();
    }

    private void validarFecha(LocalDate fecha) {
        if (fecha.isBefore(fechas.hoy())) {
            throw NegocioException.invalido("La fecha de entrega no puede ser anterior a hoy");
        }
    }

    private static NegocioException noExiste() {
        return NegocioException.noEncontrado("El pedido no existe");
    }
}
