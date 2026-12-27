package com.gestionreparto.cuenta;

import com.gestionreparto.cliente.ClienteService;
import com.gestionreparto.comun.Fechas;
import com.gestionreparto.comun.Pagina;
import com.gestionreparto.comun.errores.NegocioException;
import com.gestionreparto.comun.idempotencia.Idempotencia;
import com.gestionreparto.comun.seguridad.UsuarioActual;
import com.gestionreparto.cuenta.CuentaDtos.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Único lugar que modifica el saldo de un cliente: cada cambio deja su movimiento. */
@Service
@Transactional
public class CuentaService {

    private static final int POR_PAGINA = 50;
    private static final String PAGO = """
            SELECT p.id, p.fecha, p.cliente_id, c.nombre AS cliente, u.nombre AS vendedor, p.venta_id, p.importe, p.medio,
                   p.anulado_en, p.motivo_anulacion
            FROM pago p JOIN cliente c ON c.id = p.cliente_id JOIN usuario u ON u.id = p.vendedor_id
            """;

    public record SaldoCambio(Long clienteId) {
    }

    private final JdbcClient jdbc;
    private final ClienteService clientes;
    private final Idempotencia idempotencia;
    private final Fechas fechas;
    private final ApplicationEventPublisher eventos;

    public CuentaService(JdbcClient jdbc, ClienteService clientes, Idempotencia idempotencia, Fechas fechas,
                         ApplicationEventPublisher eventos) {
        this.jdbc = jdbc;
        this.clientes = clientes;
        this.idempotencia = idempotencia;
        this.fechas = fechas;
        this.eventos = eventos;
    }

    public PagoRespuesta pagar(DatosPago datos, UUID clave, UsuarioActual actual) {
        var id = idempotencia.ejecutar(actual.id(), clave, "pago", datos.sinUbicacion(), () -> {
            clientes.bloquearParaOperar(datos.clienteId(), actual);
            return registrarPago(datos.clienteId(), null, datos.importe(), datos.medio(), datos.latitud(),
                    datos.longitud(), actual.id());
        });
        return verPago(id);
    }

    /** Requiere el cliente ya bloqueado. */
    @Transactional(propagation = Propagation.MANDATORY)
    public Long registrarPago(Long clienteId, Long ventaId, BigDecimal importe, MedioPago medio, BigDecimal latitud,
                              BigDecimal longitud, Long usuarioId) {
        boolean ubicado = latitud != null && longitud != null;
        var id = jdbc.sql("""
                        INSERT INTO pago (cliente_id, vendedor_id, venta_id, importe, medio, latitud, longitud)
                        VALUES (:cliente, :vendedor, :venta, :importe, :medio, :latitud, :longitud) RETURNING id""")
                .param("cliente", clienteId).param("vendedor", usuarioId).param("venta", ventaId)
                .param("importe", importe).param("medio", medio.name()).param("latitud", ubicado ? latitud : null)
                .param("longitud", ubicado ? longitud : null).query(Long.class).single();
        mover(clienteId, TipoCuenta.PAGO, importe.negate(), ventaId, id, usuarioId);
        return id;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void mover(Long clienteId, TipoCuenta tipo, BigDecimal importe, Long ventaId, Long pagoId, Long usuarioId) {
        var saldo = jdbc.sql("UPDATE cliente SET saldo = saldo + ? WHERE id = ? RETURNING saldo")
                .params(importe, clienteId).query(BigDecimal.class).single();
        jdbc.sql("""
                        INSERT INTO movimiento_cuenta
                            (cliente_id, tipo, importe, saldo_resultante, venta_id, pago_id, usuario_id)
                        VALUES (:cliente, :tipo, :importe, :saldo, :venta, :pago, :usuario)""")
                .param("cliente", clienteId).param("tipo", tipo.name()).param("importe", importe).param("saldo", saldo)
                .param("venta", ventaId).param("pago", pagoId).param("usuario", usuarioId).update();
        eventos.publishEvent(new SaldoCambio(clienteId));
    }

    /** Solo pagos sueltos: el de una venta se anula junto con ella. */
    public PagoRespuesta anularPago(Long id, String motivo, UsuarioActual admin) {
        jdbc.sql("SELECT id FROM pago WHERE id = ? FOR UPDATE").param(id).query(Long.class).optional();
        var pago = verPago(id);
        if (pago.anuladoEn() != null) {
            throw NegocioException.conflicto("El pago ya está anulado");
        }
        if (pago.ventaId() != null) {
            throw NegocioException.conflicto("Este pago es parte de la venta " + pago.ventaId() + ": anulá la venta");
        }
        clientes.bloquearParaOperar(pago.clienteId(), admin);
        marcarAnulado(pago, motivo, admin.id());
        return verPago(id);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void anularPagoDeVenta(Long ventaId, String motivo, Long usuarioId) {
        jdbc.sql(PAGO + "WHERE p.venta_id = ? AND p.anulado_en IS NULL").param(ventaId).query(PagoRespuesta.class)
                .optional().ifPresent(p -> marcarAnulado(p, motivo, usuarioId));
    }

    private void marcarAnulado(PagoRespuesta pago, String motivo, Long usuarioId) {
        jdbc.sql("UPDATE pago SET anulado_en = now(), anulado_por = ?, motivo_anulacion = ? WHERE id = ?")
                .params(usuarioId, motivo.strip(), pago.id()).update();
        mover(pago.clienteId(), TipoCuenta.ANULACION_PAGO, pago.importe(), pago.ventaId(), pago.id(), usuarioId);
    }

    @Transactional(readOnly = true)
    public Pagina<PagoRespuesta> pagos(Long vendedorId, LocalDate desde, LocalDate hasta, int pagina, UsuarioActual actual) {
        return Pagina.recortar(jdbc.sql(PAGO + """
                        WHERE (CAST(:vendedor AS BIGINT) IS NULL OR p.vendedor_id = :vendedor)
                          AND (CAST(:desde AS TIMESTAMPTZ) IS NULL OR p.fecha >= :desde)
                          AND (CAST(:hasta AS TIMESTAMPTZ) IS NULL OR p.fecha < :hasta)
                        ORDER BY p.id DESC LIMIT :limite OFFSET :salto""")
                .param("vendedor", actual.esAdmin() ? vendedorId : actual.id())
                .param("desde", fechas.inicio(desde)).param("hasta", fechas.fin(hasta))
                .param("limite", POR_PAGINA + 1).param("salto", (long) Math.max(pagina, 0) * POR_PAGINA)
                .query(PagoRespuesta.class).list(), POR_PAGINA);
    }

    /** El vendedor ve lo suyo; el admin, lo de un vendedor o lo de todos. */
    @Transactional(readOnly = true)
    public ControlDia control(LocalDate dia, Long vendedorId, UsuarioActual actual) {
        var fecha = dia == null ? fechas.hoy() : dia;
        return jdbc.sql("""
                        SELECT CAST(:fecha AS DATE) AS fecha, v.ventas, v.vendido, p.* FROM (
                            SELECT count(*) AS ventas, COALESCE(sum(total), 0) AS vendido FROM venta
                            WHERE anulada_en IS NULL AND fecha >= :desde AND fecha < :hasta
                              AND (CAST(:vendedor AS BIGINT) IS NULL OR vendedor_id = :vendedor)
                        ) v CROSS JOIN (
                            SELECT COALESCE(sum(importe), 0) AS cobrado,
                                   COALESCE(sum(importe) FILTER (WHERE medio = 'EFECTIVO'), 0) AS efectivo,
                                   COALESCE(sum(importe) FILTER (WHERE medio = 'ELECTRONICO'), 0) AS electronico,
                                   COALESCE(sum(importe) FILTER (WHERE medio IS NULL), 0) AS sin_indicar
                            FROM pago WHERE anulado_en IS NULL AND fecha >= :desde AND fecha < :hasta
                              AND (CAST(:vendedor AS BIGINT) IS NULL OR vendedor_id = :vendedor)
                        ) p""")
                .param("fecha", fecha).param("desde", fechas.inicio(fecha)).param("hasta", fechas.fin(fecha))
                .param("vendedor", actual.esAdmin() ? vendedorId : actual.id()).query(ControlDia.class).single();
    }

    @Transactional(readOnly = true)
    public Pagina<MovimientoCuenta> cuenta(Long clienteId, int pagina, UsuarioActual actual) {
        clientes.buscarVisible(clienteId, actual);
        return Pagina.recortar(jdbc.sql("""
                        SELECT m.id, m.fecha, m.tipo, m.importe, m.saldo_resultante, m.venta_id, m.pago_id,
                               u.nombre AS usuario
                        FROM movimiento_cuenta m JOIN usuario u ON u.id = m.usuario_id
                        WHERE m.cliente_id = ? ORDER BY m.id DESC LIMIT ? OFFSET ?""")
                .params(clienteId, POR_PAGINA + 1, (long) Math.max(pagina, 0) * POR_PAGINA)
                .query(MovimientoCuenta.class).list(), POR_PAGINA);
    }

    /** Pedidos, boletas y pagos sueltos. El pago hecho en una venta se ve en su boleta. */
    @Transactional(readOnly = true)
    public Pagina<Historial> historial(Long clienteId, int pagina, UsuarioActual actual) {
        clientes.buscarVisible(clienteId, actual);
        return Pagina.recortar(jdbc.sql("""
                        SELECT h.*, u.nombre AS vendedor FROM (
                            SELECT 'PEDIDO' AS tipo, id, creado_en AS fecha, total AS importe,
                                   CAST(NULL AS NUMERIC) AS pagado, estado, COALESCE(entregado_por, creado_por) AS usuario_id
                            FROM pedido WHERE cliente_id = :cliente
                            UNION ALL
                            SELECT 'VENTA', id, fecha, total, pagado,
                                   CASE WHEN anulada_en IS NOT NULL THEN 'ANULADO' END, vendedor_id
                            FROM venta WHERE cliente_id = :cliente
                            UNION ALL
                            SELECT 'PAGO', id, fecha, importe, NULL,
                                   CASE WHEN anulado_en IS NOT NULL THEN 'ANULADO' END, vendedor_id
                            FROM pago WHERE cliente_id = :cliente AND venta_id IS NULL
                        ) h JOIN usuario u ON u.id = h.usuario_id
                        ORDER BY h.fecha DESC, h.tipo, h.id DESC LIMIT :limite OFFSET :salto""")
                .param("cliente", clienteId).param("limite", POR_PAGINA + 1)
                .param("salto", (long) Math.max(pagina, 0) * POR_PAGINA).query(Historial.class).list(), POR_PAGINA);
    }

    @Transactional(readOnly = true)
    public Deudores deudores(Long vendedorId, UsuarioActual actual) {
        var lista = jdbc.sql("""
                        SELECT c.id, c.nombre, c.telefono, u.nombre AS vendedor, c.saldo
                        FROM cliente c JOIN usuario u ON u.id = c.vendedor_id
                        WHERE c.saldo > 0 AND (CAST(:vendedor AS BIGINT) IS NULL OR c.vendedor_id = :vendedor)
                        ORDER BY c.saldo DESC, c.id""")
                .param("vendedor", actual.esAdmin() ? vendedorId : actual.id()).query(Deudor.class).list();
        return new Deudores(lista.stream().map(Deudor::saldo).reduce(BigDecimal.ZERO, BigDecimal::add), lista);
    }

    private PagoRespuesta verPago(Long id) {
        return jdbc.sql(PAGO + "WHERE p.id = ?").param(id).query(PagoRespuesta.class).optional()
                .orElseThrow(() -> NegocioException.noEncontrado("El pago no existe"));
    }
}
