package com.gestionreparto.vehiculo;

import com.gestionreparto.comun.Pagina;
import com.gestionreparto.comun.Texto;
import com.gestionreparto.comun.errores.NegocioException;
import com.gestionreparto.vehiculo.VehiculoDtos.*;
import java.sql.Timestamp;
import java.util.List;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

/** Único lugar que modifica stock: cada cambio deja su movimiento. */
@Service
public class StockService {

    private static final int POR_PAGINA = 50;

    public record StockCambio(Long vehiculoId) {
    }

    /** Qué provocó el movimiento, para poder rastrearlo. */
    public record Origen(Long ventaId, Long alertaId) {
        static final Origen MANUAL = new Origen(null, null);

        public static Origen venta(Long id) {
            return new Origen(id, null);
        }

        public static Origen alerta(Long id) {
            return new Origen(null, id);
        }
    }

    private final JdbcClient jdbc;
    private final ApplicationEventPublisher eventos;
    private final SimpMessagingTemplate mensajes;

    public StockService(JdbcClient jdbc, ApplicationEventPublisher eventos, SimpMessagingTemplate mensajes) {
        this.jdbc = jdbc;
        this.eventos = eventos;
        this.mensajes = mensajes;
    }

    /**
     * Aplica las cantidades (con signo) y devuelve el stock resultante por producto. La suma es atómica en la
     * base y siempre en orden de producto, para que dos operaciones a la vez no se pisen ni se traben.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Map<Long, Integer> mover(Long vehiculoId, TipoMovimiento tipo, SortedMap<Long, Integer> cantidades,
                                    Long usuarioId, String motivo) {
        return mover(vehiculoId, tipo, cantidades, usuarioId, motivo, Origen.MANUAL);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Map<Long, Integer> mover(Long vehiculoId, TipoMovimiento tipo, SortedMap<Long, Integer> cantidades,
                                    Long usuarioId, String motivo, Origen origen) {
        var resultantes = new TreeMap<Long, Integer>();
        cantidades.forEach((productoId, cantidad) -> {
            int resultante = jdbc.sql("""
                            INSERT INTO stock_vehiculo (vehiculo_id, producto_id, cantidad) VALUES (?, ?, ?)
                            ON CONFLICT (vehiculo_id, producto_id)
                            DO UPDATE SET cantidad = stock_vehiculo.cantidad + excluded.cantidad
                            RETURNING cantidad""")
                    .params(vehiculoId, productoId, cantidad).query(Integer.class).single();
            jdbc.sql("""
                            INSERT INTO movimiento_stock
                                (vehiculo_id, producto_id, tipo, cantidad, stock_resultante, usuario_id, motivo, venta_id,
                                 alerta_id)
                            VALUES (:vehiculo, :producto, :tipo, :cantidad, :resultante, :usuario, :motivo, :venta,
                                    :alerta)""")
                    .param("vehiculo", vehiculoId).param("producto", productoId).param("tipo", tipo.name())
                    .param("cantidad", cantidad).param("resultante", resultante).param("usuario", usuarioId)
                    .param("motivo", Texto.oNulo(motivo)).param("venta", origen.ventaId())
                    .param("alerta", origen.alertaId()).update();
            resultantes.put(productoId, resultante);
        });
        eventos.publishEvent(new StockCambio(vehiculoId));
        return resultantes;
    }

    /** Avisa qué vehículo cambió, sin cantidades: así un mensaje demorado nunca muestra un stock viejo. */
    @TransactionalEventListener
    void avisar(StockCambio cambio) {
        mensajes.convertAndSend("/topic/admin/stock", cambio);
    }

    @Transactional(readOnly = true)
    public List<StockRespuesta> stock(Long vehiculoId) {
        return jdbc.sql("""
                        SELECT p.id AS producto_id, p.nombre AS producto, s.cantidad
                        FROM stock_vehiculo s JOIN producto p ON p.id = s.producto_id
                        WHERE s.vehiculo_id = ? AND s.cantidad <> 0
                        ORDER BY lower(p.nombre), p.id""")
                .param(vehiculoId).query(StockRespuesta.class).list();
    }

    @Transactional(readOnly = true)
    public Pagina<MovimientoRespuesta> movimientos(Long vehiculoId, Long productoId, int pagina) {
        var filas = jdbc.sql("""
                        SELECT m.*, p.nombre AS producto, u.nombre AS usuario
                        FROM movimiento_stock m
                        JOIN producto p ON p.id = m.producto_id
                        JOIN usuario u ON u.id = m.usuario_id
                        WHERE m.vehiculo_id = :vehiculo
                          AND (CAST(:producto AS BIGINT) IS NULL OR m.producto_id = :producto)
                        ORDER BY m.id DESC LIMIT :limite OFFSET :desde""")
                .param("vehiculo", vehiculoId).param("producto", productoId)
                .param("limite", POR_PAGINA + 1).param("desde", (long) Math.max(pagina, 0) * POR_PAGINA)
                .query((rs, i) -> new MovimientoRespuesta(rs.getLong("id"), TipoMovimiento.valueOf(rs.getString("tipo")),
                        rs.getLong("producto_id"), rs.getString("producto"), rs.getInt("cantidad"),
                        rs.getInt("stock_resultante"), rs.getString("usuario"), rs.getString("motivo"),
                        rs.getObject("fecha", Timestamp.class).toInstant(), rs.getObject("venta_id", Long.class)))
                .list();
        return Pagina.recortar(filas, POR_PAGINA);
    }

    void exigirVacio(Long vehiculoId) {
        if (!stock(vehiculoId).isEmpty()) {
            throw NegocioException.conflicto("El vehículo todavía tiene stock. Ajustalo a cero antes de desactivarlo");
        }
    }
}
