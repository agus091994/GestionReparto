package com.gestionreparto.panel;

import com.gestionreparto.alerta.AlertaService;
import com.gestionreparto.comun.Fechas;
import com.gestionreparto.comun.seguridad.UsuarioActual;
import com.gestionreparto.cuenta.CuentaService;
import com.gestionreparto.cuenta.CuentaService.SaldoCambio;
import com.gestionreparto.panel.PanelDtos.*;
import com.gestionreparto.transferencia.TransferenciaService;
import com.gestionreparto.vehiculo.VehiculoDtos.StockRespuesta;
import com.gestionreparto.venta.VentaService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

@Service
public class PanelService {

    private static final int ULTIMAS = 10;
    private static final int ALERTAS = 5;

    private record Deuda(BigDecimal total, long clientes) {
    }

    private final JdbcClient jdbc;
    private final VentaService ventas;
    private final AlertaService alertas;
    private final CuentaService cuenta;
    private final TransferenciaService transferencias;
    private final Fechas fechas;
    private final SimpMessagingTemplate mensajes;

    public PanelService(JdbcClient jdbc, VentaService ventas, AlertaService alertas, CuentaService cuenta,
                        TransferenciaService transferencias, Fechas fechas, SimpMessagingTemplate mensajes) {
        this.jdbc = jdbc;
        this.ventas = ventas;
        this.alertas = alertas;
        this.cuenta = cuenta;
        this.transferencias = transferencias;
        this.fechas = fechas;
        this.mensajes = mensajes;
    }

    /** Ventas, cobros y anulaciones: todos cambian un saldo. */
    @TransactionalEventListener
    void avisar(SaldoCambio cambio) {
        mensajes.convertAndSend("/topic/admin/cuenta", cambio);
    }

    /** Todas las consultas miran el mismo instante, para que los totales coincidan con las listas. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Panel ver(LocalDate dia, Long vendedorId, UsuarioActual admin) {
        var fecha = dia == null ? fechas.hoy() : dia;
        var vendedores = actividad(fecha, vendedorId);
        var ultimas = ventas.listar(vendedorId, fecha, fecha, 0, admin).items().stream().limit(ULTIMAS).toList();
        var deuda = deuda(vendedorId);
        return new Panel(fecha, vendedores.stream().mapToLong(Actividad::ventas).sum(),
                vendedores.stream().map(Actividad::vendido).reduce(BigDecimal.ZERO, BigDecimal::add),
                vendedores.stream().map(Actividad::cobrado).reduce(BigDecimal.ZERO, BigDecimal::add),
                deuda.total(), deuda.clientes(), alertas(vendedorId), ultimas, vendedores, vehiculos(vendedorId),
                alertas.pendientesDe(vendedorId, ALERTAS), transferencias.pendientesDe(vendedorId),
                cuenta.control(fecha, vendedorId, admin));
    }

    /** Todos los vendedores activos, y cualquier otro usuario que haya vendido o cobrado ese día. */
    private List<Actividad> actividad(LocalDate fecha, Long vendedorId) {
        return jdbc.sql("""
                        WITH ventas AS (
                            SELECT vendedor_id, count(*) AS cantidad, sum(total) AS total
                            FROM venta WHERE anulada_en IS NULL AND fecha >= :desde AND fecha < :hasta GROUP BY vendedor_id
                        ), cobros AS (
                            SELECT vendedor_id, sum(importe) AS total
                            FROM pago WHERE anulado_en IS NULL AND fecha >= :desde AND fecha < :hasta GROUP BY vendedor_id
                        ), visita AS (
                            SELECT DISTINCT ON (vendedor_id) * FROM (
                                SELECT vendedor_id, cliente_id, fecha, latitud, longitud, id
                                FROM venta WHERE fecha >= :desde AND fecha < :hasta
                                UNION ALL
                                SELECT vendedor_id, cliente_id, fecha, latitud, longitud, id
                                FROM pago WHERE venta_id IS NULL AND fecha >= :desde AND fecha < :hasta
                            ) x ORDER BY vendedor_id, fecha DESC, id DESC
                        )
                        SELECT u.id AS vendedor_id, u.nombre AS vendedor, COALESCE(ve.cantidad, 0) AS ventas,
                               COALESCE(ve.total, 0) AS vendido, COALESCE(co.total, 0) AS cobrado,
                               vi.cliente_id, c.nombre AS cliente, c.direccion, vi.fecha AS visita, vi.latitud, vi.longitud,
                               COALESCE(NULLIF(vh.descripcion, ''), vh.patente) AS vehiculo,
                               (SELECT count(*) FROM alerta_stock a JOIN venta v ON v.id = a.venta_id
                                WHERE a.resuelta_en IS NULL AND v.vendedor_id = u.id) AS alertas
                        FROM usuario u
                        LEFT JOIN vehiculo vh ON vh.vendedor_id = u.id
                        LEFT JOIN ventas ve ON ve.vendedor_id = u.id
                        LEFT JOIN cobros co ON co.vendedor_id = u.id
                        -- Un administrador que registra un pago no visitó al cliente
                        LEFT JOIN visita vi ON vi.vendedor_id = u.id AND u.rol = 'VENDEDOR'
                        LEFT JOIN cliente c ON c.id = vi.cliente_id
                        WHERE (CAST(:vendedor AS BIGINT) IS NULL OR u.id = :vendedor)
                          AND ((u.rol = 'VENDEDOR' AND u.activo) OR ve.cantidad > 0 OR co.total > 0 OR vi.fecha IS NOT NULL)
                        ORDER BY vi.fecha DESC NULLS LAST, u.nombre, u.id""")
                .param("desde", fechas.inicio(fecha)).param("hasta", fechas.fin(fecha)).param("vendedor", vendedorId)
                .query(Actividad.class).list();
    }

    private Deuda deuda(Long vendedorId) {
        return jdbc.sql("""
                        SELECT COALESCE(sum(saldo), 0) AS total, count(*) AS clientes FROM cliente
                        WHERE saldo > 0 AND (CAST(:vendedor AS BIGINT) IS NULL OR vendedor_id = :vendedor)""")
                .param("vendedor", vendedorId).query(Deuda.class).single();
    }

    private long alertas(Long vendedorId) {
        return jdbc.sql("""
                        SELECT count(*) FROM alerta_stock a JOIN venta v ON v.id = a.venta_id
                        WHERE a.resuelta_en IS NULL AND (CAST(:vendedor AS BIGINT) IS NULL OR v.vendedor_id = :vendedor)""")
                .param("vendedor", vendedorId).query(Long.class).single();
    }

    private List<StockVehiculo> vehiculos(Long vendedorId) {
        record Fila(Long id, String patente, String descripcion, String vendedor, Long productoId, String producto,
                    Integer cantidad) {
        }
        var vehiculos = new LinkedHashMap<Long, StockVehiculo>();
        jdbc.sql("""
                        SELECT v.id, v.patente, NULLIF(v.descripcion, '') AS descripcion, u.nombre AS vendedor,
                               p.id AS producto_id, p.nombre AS producto, s.cantidad
                        FROM vehiculo v
                        LEFT JOIN usuario u ON u.id = v.vendedor_id
                        LEFT JOIN stock_vehiculo s ON s.vehiculo_id = v.id AND s.cantidad <> 0
                        LEFT JOIN producto p ON p.id = s.producto_id
                        WHERE v.activo AND (CAST(:vendedor AS BIGINT) IS NULL OR v.vendedor_id = :vendedor)
                        ORDER BY v.patente, lower(p.nombre), p.id""")
                .param("vendedor", vendedorId).query(Fila.class).list().forEach(f -> {
                    var v = vehiculos.computeIfAbsent(f.id(), id -> new StockVehiculo(id, f.patente(),
                            f.descripcion(), f.vendedor(), new ArrayList<>()));
                    if (f.productoId() != null) {
                        v.items().add(new StockRespuesta(f.productoId(), f.producto(), f.cantidad()));
                    }
                });
        return List.copyOf(vehiculos.values());
    }
}
