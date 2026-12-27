package com.gestionreparto.alerta;

import com.gestionreparto.alerta.AlertaDtos.*;
import com.gestionreparto.comun.Fechas;
import com.gestionreparto.comun.Pagina;
import com.gestionreparto.comun.Texto;
import com.gestionreparto.comun.errores.NegocioException;
import com.gestionreparto.comun.idempotencia.Idempotencia;
import com.gestionreparto.comun.seguridad.UsuarioActual;
import com.gestionreparto.vehiculo.StockService;
import com.gestionreparto.vehiculo.StockService.Origen;
import com.gestionreparto.vehiculo.TipoMovimiento;
import com.gestionreparto.vehiculo.Vehiculo;
import com.gestionreparto.vehiculo.VehiculoRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

/** Diferencias entre lo que figuraba en un vehículo y lo que se vendió. La alerta se bloquea antes que el stock. */
@Service
public class AlertaService {

    private static final int POR_PAGINA = 50;
    private static final String CONSULTA = """
            SELECT a.id, v.fecha, a.venta_id, v.cliente_id, c.nombre AS cliente, u.nombre AS vendedor, v.vehiculo_id,
                   ve.patente AS vehiculo, a.producto_id, i.producto, i.stock_previo, i.cantidad,
                   i.stock_previo - i.cantidad AS diferencia, v.motivo_sin_stock AS motivo,
                   COALESCE(s.cantidad, 0) AS stock_actual, a.causa, a.nota, a.resuelta_en,
                   r.nombre AS resuelta_por, m.cantidad AS ajuste
            FROM alerta_stock a
            JOIN venta v ON v.id = a.venta_id
            JOIN venta_item i ON i.venta_id = a.venta_id AND i.producto_id = a.producto_id
            JOIN cliente c ON c.id = v.cliente_id
            JOIN usuario u ON u.id = v.vendedor_id
            JOIN vehiculo ve ON ve.id = v.vehiculo_id
            LEFT JOIN stock_vehiculo s ON s.vehiculo_id = v.vehiculo_id AND s.producto_id = a.producto_id
            LEFT JOIN usuario r ON r.id = a.resuelta_por
            LEFT JOIN movimiento_stock m ON m.alerta_id = a.id
            """;

    /** nuevas viene vacía cuando solo se resolvieron alertas. */
    public record AlertasCambio(List<Nueva> nuevas) {
    }

    public record Nueva(Long id, String vendedor, String producto, int stock, int cantidad) {
    }

    private final JdbcClient jdbc;
    private final StockService stock;
    private final VehiculoRepository vehiculos;
    private final Idempotencia idempotencia;
    private final Fechas fechas;
    private final ApplicationEventPublisher eventos;
    private final SimpMessagingTemplate mensajes;

    public AlertaService(JdbcClient jdbc, StockService stock, VehiculoRepository vehiculos, Idempotencia idempotencia,
                         Fechas fechas, ApplicationEventPublisher eventos, SimpMessagingTemplate mensajes) {
        this.jdbc = jdbc;
        this.stock = stock;
        this.vehiculos = vehiculos;
        this.idempotencia = idempotencia;
        this.fechas = fechas;
        this.eventos = eventos;
        this.mensajes = mensajes;
    }

    /** Una alerta por cada producto de la venta que no alcanzaba. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void generar(Long ventaId) {
        jdbc.sql("""
                        INSERT INTO alerta_stock (venta_id, producto_id)
                        SELECT venta_id, producto_id FROM venta_item
                        WHERE venta_id = ? AND stock_previo < cantidad ORDER BY producto_id""")
                .param(ventaId).update();
        var nuevas = jdbc.sql(CONSULTA + "WHERE a.venta_id = ? ORDER BY a.id").param(ventaId)
                .query(AlertaRespuesta.class).list().stream()
                .map(a -> new Nueva(a.id(), a.vendedor(), a.producto(), a.stockPrevio(), a.cantidad())).toList();
        eventos.publishEvent(new AlertasCambio(nuevas));
    }

    /** Anular la venta devuelve el stock, así que la diferencia ya queda explicada. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void cerrarPorAnulacion(Long ventaId, Long adminId) {
        int cerradas = jdbc.sql("""
                        UPDATE alerta_stock SET causa = ?, nota = 'Se anuló la venta', resuelta_en = now(), resuelta_por = ?
                        WHERE venta_id = ? AND resuelta_en IS NULL""")
                .params(Causa.VENTA_MAL_CARGADA.name(), adminId, ventaId).update();
        if (cerradas > 0) {
            eventos.publishEvent(new AlertasCambio(List.of()));
        }
    }

    @TransactionalEventListener
    void avisar(AlertasCambio cambio) {
        mensajes.convertAndSend("/topic/admin/alertas", cambio);
    }

    @Transactional
    public AlertaRespuesta resolver(Long id, Resolver datos, UUID clave, UsuarioActual admin) {
        idempotencia.ejecutar(admin.id(), clave, "resolver-alerta:" + id, datos, () -> {
            boolean pendiente = jdbc.sql("SELECT resuelta_en IS NULL FROM alerta_stock WHERE id = ? FOR UPDATE")
                    .param(id).query(Boolean.class).optional().orElseThrow(AlertaService::noExiste);
            if (!pendiente) {
                throw NegocioException.conflicto("La alerta ya está resuelta");
            }
            var nota = Texto.oNulo(datos.nota());
            if (datos.ajuste() != null) {
                ajustar(ver(id), datos, nota, admin);
            }
            jdbc.sql("UPDATE alerta_stock SET causa = ?, nota = ?, resuelta_en = now(), resuelta_por = ? WHERE id = ?")
                    .params(datos.causa().name(), nota, admin.id(), id).update();
            eventos.publishEvent(new AlertasCambio(List.of()));
            return id;
        });
        return ver(id);
    }

    private void ajustar(AlertaRespuesta alerta, Resolver datos, String nota, UsuarioActual admin) {
        if (datos.ajuste() == 0) {
            throw NegocioException.invalido("El ajuste no puede ser cero");
        }
        if (vehiculos.retener(alerta.vehiculoId()).filter(Vehiculo::isActivo).isEmpty()) {
            throw NegocioException.conflicto("El vehículo está inactivo: activalo para ajustar su stock");
        }
        var motivo = "Alerta " + alerta.id() + ": " + datos.causa().texto + (nota == null ? "" : ". " + nota);
        stock.mover(alerta.vehiculoId(), TipoMovimiento.AJUSTE, new TreeMap<>(Map.of(alerta.productoId(), datos.ajuste())),
                admin.id(), motivo, Origen.alerta(alerta.id()));
    }

    @Transactional(readOnly = true)
    public AlertaRespuesta ver(Long id) {
        return jdbc.sql(CONSULTA + "WHERE a.id = ?").param(id).query(AlertaRespuesta.class).optional()
                .orElseThrow(AlertaService::noExiste);
    }

    @Transactional(readOnly = true)
    public Pagina<AlertaRespuesta> listar(Estado estado, int pagina) {
        return Pagina.recortar(jdbc.sql(CONSULTA + """
                        WHERE (a.resuelta_en IS NULL) = :pendiente
                        ORDER BY a.resuelta_en DESC NULLS LAST, a.id DESC LIMIT :limite OFFSET :salto""")
                .param("pendiente", estado == Estado.PENDIENTE)
                .param("limite", POR_PAGINA + 1).param("salto", (long) Math.max(pagina, 0) * POR_PAGINA)
                .query(AlertaRespuesta.class).list(), POR_PAGINA);
    }

    /** Las últimas sin resolver, de un vendedor o de todos. */
    @Transactional(readOnly = true)
    public List<AlertaRespuesta> pendientesDe(Long vendedorId, int limite) {
        return jdbc.sql(CONSULTA + """
                        WHERE a.resuelta_en IS NULL AND (CAST(:vendedor AS BIGINT) IS NULL OR v.vendedor_id = :vendedor)
                        ORDER BY a.id DESC LIMIT :limite""")
                .param("vendedor", vendedorId).param("limite", limite).query(AlertaRespuesta.class).list();
    }

    @Transactional(readOnly = true)
    public Pendientes pendientes() {
        return new Pendientes(jdbc.sql("SELECT count(*) FROM alerta_stock WHERE resuelta_en IS NULL")
                .query(Long.class).single());
    }

    /**
     * Un stock que ya estaba en negativo se cuenta como cero: si no, cada venta volvería a sumar el faltante
     * de las anteriores.
     */
    @Transactional(readOnly = true)
    public List<Diferencia> reporte(Long vendedorId, LocalDate desde, LocalDate hasta) {
        return jdbc.sql("""
                        SELECT v.vendedor_id, u.nombre AS vendedor, a.producto_id, p.nombre AS producto,
                               count(*) AS alertas, count(*) FILTER (WHERE a.resuelta_en IS NULL) AS pendientes,
                               sum(i.cantidad - greatest(i.stock_previo, 0)) AS unidades
                        FROM alerta_stock a
                        JOIN venta v ON v.id = a.venta_id
                        JOIN venta_item i ON i.venta_id = a.venta_id AND i.producto_id = a.producto_id
                        JOIN usuario u ON u.id = v.vendedor_id
                        JOIN producto p ON p.id = a.producto_id
                        WHERE v.anulada_en IS NULL
                          AND (CAST(:vendedor AS BIGINT) IS NULL OR v.vendedor_id = :vendedor)
                          AND (CAST(:desde AS TIMESTAMPTZ) IS NULL OR v.fecha >= :desde)
                          AND (CAST(:hasta AS TIMESTAMPTZ) IS NULL OR v.fecha < :hasta)
                        GROUP BY v.vendedor_id, u.nombre, a.producto_id, p.nombre
                        ORDER BY unidades DESC, u.nombre, p.nombre""")
                .param("vendedor", vendedorId).param("desde", fechas.inicio(desde)).param("hasta", fechas.fin(hasta))
                .query(Diferencia.class).list();
    }

    private static NegocioException noExiste() {
        return NegocioException.noEncontrado("La alerta no existe");
    }
}
