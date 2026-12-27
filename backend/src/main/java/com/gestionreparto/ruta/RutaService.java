package com.gestionreparto.ruta;

import com.gestionreparto.comun.Fechas;
import com.gestionreparto.comun.errores.NegocioException;
import com.gestionreparto.comun.seguridad.UsuarioActual;
import com.gestionreparto.ruta.Cercania.Punto;
import com.gestionreparto.ruta.RutaDtos.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * La ruta de un día son los clientes a los que les toca por sus días fijos más los agregados a mano. Una visita
 * está hecha si ese día el cliente compró, pagó o se la marcó; si no, al día siguiente figura como atrasada.
 */
@Service
@Transactional
public class RutaService {

    /** Hasta cuántos días atrás se buscan visitas fijas sin hacer. */
    private static final int DIAS_ATRAS = 60;

    /** Lo vendido o cobrado por un vendedor a un cliente desde un momento. Un pago que registra el admin no es una visita. */
    private static final String COMPRO = """
            SELECT 1 FROM venta v WHERE v.cliente_id = %1$s AND v.anulada_en IS NULL AND v.fecha >= %2$s""";
    private static final String PAGO = """
            SELECT 1 FROM pago pa JOIN usuario pu ON pu.id = pa.vendedor_id AND pu.rol = 'VENDEDOR'
            WHERE pa.cliente_id = %1$s AND pa.anulado_en IS NULL AND pa.fecha >= %2$s""";

    /** Visitas de días anteriores que no se hicieron ni ese día ni después, y que nadie pasó ni descartó. */
    private static final String FALTANTES = """
            WITH esperada AS (
                SELECT c.id AS cliente_id, CAST(d AS DATE) AS fecha
                FROM cliente c
                JOIN dia_visita dv ON dv.cliente_id = c.id
                CROSS JOIN LATERAL generate_series(CAST(greatest(dv.desde, CAST(:hoy AS DATE) - :atras) AS TIMESTAMP),
                                                   CAST(CAST(:hoy AS DATE) - 1 AS TIMESTAMP), INTERVAL '1 day') d
                WHERE c.vendedor_id = :vendedor AND c.activo AND extract(isodow FROM d) = dv.dia
                UNION
                SELECT vi.cliente_id, vi.fecha FROM visita vi JOIN cliente c ON c.id = vi.cliente_id
                WHERE c.vendedor_id = :vendedor AND c.activo AND vi.agregada AND vi.fecha < :hoy
            ), faltante AS (
                SELECT e.cliente_id, e.fecha FROM esperada e
                WHERE NOT EXISTS (SELECT 1 FROM visita q WHERE q.cliente_id = e.cliente_id AND q.fecha = e.fecha
                                    AND q.estado = 'QUITADA')
                  AND NOT EXISTS (SELECT 1 FROM visita q WHERE q.cliente_id = e.cliente_id AND q.fecha >= e.fecha
                                    AND q.estado = 'VISITADA')
                  AND NOT EXISTS (%s)
                  AND NOT EXISTS (%s)
            )
            """.formatted(COMPRO.formatted("e.cliente_id", "CAST(e.fecha AS TIMESTAMP) AT TIME ZONE :zona"),
            PAGO.formatted("e.cliente_id", "CAST(e.fecha AS TIMESTAMP) AT TIME ZONE :zona"));

    private record Fila(Long clienteId, String cliente, String direccion, String telefono, String notas,
                        BigDecimal latitud, BigDecimal longitud, boolean programada, boolean visitado,
                        boolean marcada, Long ventaId) {
        Parada con(List<PedidoParada> pedidos) {
            return new Parada(clienteId, cliente, direccion, telefono, notas, latitud, longitud, programada, visitado,
                    marcada, ventaId, pedidos);
        }
    }

    private final JdbcClient jdbc;
    private final Fechas fechas;

    public RutaService(JdbcClient jdbc, Fechas fechas) {
        this.jdbc = jdbc;
        this.fechas = fechas;
    }

    @Transactional(readOnly = true)
    public RutaRespuesta ver(LocalDate fecha, Long vendedorId, UsuarioActual actual) {
        if (actual.esAdmin() && vendedorId == null) {
            throw NegocioException.invalido("Elegí un vendedor");
        }
        return ver(fecha == null ? fechas.hoy() : fecha, actual.esAdmin() ? vendedorId : actual.id());
    }

    private RutaRespuesta ver(LocalDate fecha, Long vendedorId) {
        var pedidos = jdbc.sql("""
                        SELECT p.id, p.cliente_id, p.fecha_entrega, p.total
                        FROM pedido p JOIN cliente c ON c.id = p.cliente_id
                        WHERE p.estado = 'PENDIENTE' AND c.vendedor_id = :vendedor AND p.fecha_entrega <= :fecha
                        ORDER BY p.fecha_entrega, p.id""")
                .param("vendedor", vendedorId).param("fecha", fecha).query(PedidoParada.class).list().stream()
                .collect(Collectors.groupingBy(PedidoParada::clienteId));
        var enRuta = new ArrayList<Parada>();
        var disponibles = new ArrayList<Parada>();
        for (var f : clientes(fecha, vendedorId, false)) {
            enRuta.add(f.con(pedidos.getOrDefault(f.clienteId(), List.of())));
        }
        var ids = enRuta.stream().map(Parada::clienteId).collect(Collectors.toSet());
        if (!ids.containsAll(pedidos.keySet())) {
            clientes(fecha, vendedorId, true).stream().filter(f -> pedidos.containsKey(f.clienteId()))
                    .forEach(f -> disponibles.add(f.con(pedidos.get(f.clienteId()))));
        }
        return new RutaRespuesta(fecha, enRuta, disponibles,
                fecha.equals(fechas.hoy()) ? atrasadas(vendedorId, ids) : List.of());
    }

    /** Los que están en la ruta del día, primero los visitados; o los que no están. */
    private List<Fila> clientes(LocalDate fecha, Long vendedorId, boolean fuera) {
        return jdbc.sql("""
                        SELECT * FROM (
                            SELECT c.id AS cliente_id, c.nombre AS cliente, c.direccion, c.telefono, c.notas, c.latitud,
                                   c.longitud, dv.cliente_id IS NOT NULL AS programada, vi.orden,
                                   COALESCE(vi.estado = 'VISITADA', FALSE) AS marcada, ve.id AS venta_id,
                                   (COALESCE(vi.estado = 'VISITADA', FALSE) OR ve.id IS NOT NULL
                                       OR EXISTS (%s AND pa.fecha < :hasta)) AS visitado,
                                   (COALESCE(vi.estado, '') <> 'QUITADA' AND (dv.cliente_id IS NOT NULL
                                       OR COALESCE(vi.agregada OR vi.estado = 'VISITADA', FALSE))) AS en_ruta
                            FROM cliente c
                            LEFT JOIN visita vi ON vi.cliente_id = c.id AND vi.fecha = :fecha
                            LEFT JOIN dia_visita dv ON dv.cliente_id = c.id AND dv.dia = :dia AND dv.desde <= :fecha
                            LEFT JOIN LATERAL (
                                SELECT v.id FROM venta v WHERE v.cliente_id = c.id AND v.anulada_en IS NULL
                                    AND v.fecha >= :inicio AND v.fecha < :hasta ORDER BY v.id DESC LIMIT 1
                            ) ve ON TRUE
                            WHERE c.vendedor_id = :vendedor AND c.activo
                        ) x WHERE en_ruta <> :fuera
                        ORDER BY visitado DESC, orden NULLS LAST, lower(cliente), cliente_id"""
                        .formatted(PAGO.formatted("c.id", ":inicio")))
                .param("fecha", fecha).param("dia", fecha.getDayOfWeek().getValue()).param("vendedor", vendedorId)
                .param("inicio", fechas.inicio(fecha)).param("hasta", fechas.fin(fecha)).param("fuera", fuera)
                .query(Fila.class).list();
    }

    /** Una por cliente. Si hoy ya está en la ruta, no hace falta reclamarlo. */
    private List<Atrasada> atrasadas(Long vendedorId, Set<Long> enRuta) {
        return jdbc.sql(FALTANTES + """
                        SELECT c.id AS cliente_id, c.nombre AS cliente, c.direccion, max(f.fecha) AS fecha
                        FROM faltante f JOIN cliente c ON c.id = f.cliente_id
                        GROUP BY c.id ORDER BY max(f.fecha) DESC, lower(c.nombre), c.id""")
                .param("hoy", fechas.hoy()).param("atras", DIAS_ATRAS).param("zona", fechas.zona().getId())
                .param("vendedor", vendedorId).query(Atrasada.class).list().stream()
                .filter(a -> !enRuta.contains(a.clienteId())).toList();
    }

    /** Solo cambia el orden: lo que la pantalla no conocía queda al final y no se pierde. */
    public RutaRespuesta ordenar(Orden datos, UsuarioActual actual) {
        exigirVigente(datos.fecha());
        var pendientes = clientes(datos.fecha(), actual.id(), false).stream().filter(f -> !f.visitado())
                .collect(Collectors.toMap(Fila::clienteId, Function.identity(), (a, b) -> a, LinkedHashMap::new));
        var ids = new LinkedHashSet<>(datos.clienteIds());
        ids.retainAll(pendientes.keySet());
        ids.addAll(pendientes.keySet());
        var filas = ids.stream().map(pendientes::get).toList();
        int orden = 1;
        for (var f : datos.ordenar() ? ordenar(filas, datos) : filas) {
            jdbc.sql("""
                            INSERT INTO visita (cliente_id, fecha, estado, agregada, orden) VALUES (?, ?, 'PENDIENTE', FALSE, ?)
                            ON CONFLICT (cliente_id, fecha) DO UPDATE SET orden = excluded.orden""")
                    .params(f.clienteId(), datos.fecha(), orden++).update();
        }
        return ver(datos.fecha(), actual.id());
    }

    public RutaRespuesta marcar(Marcar datos, UsuarioActual actual) {
        exigirVigente(datos.fecha());
        if (datos.estado() == EstadoVisita.VISITADA && !datos.fecha().equals(fechas.hoy())) {
            throw NegocioException.invalido("Solo se puede marcar como visitado un cliente de hoy");
        }
        exigirPropios(datos.clienteIds(), actual);
        datos.clienteIds().forEach(id -> anotar(id, datos.fecha(), datos.estado()));
        return ver(datos.fecha(), actual.id());
    }

    /** Lo de días anteriores se resuelve todo junto, aunque el cliente haya faltado varias veces. */
    public RutaRespuesta pasar(Pasar datos, UsuarioActual actual) {
        var hoy = fechas.hoy();
        if (datos.hasta() != null) {
            exigirVigente(datos.hasta());
            if (datos.hasta().equals(datos.desde())) {
                throw NegocioException.invalido("Elegí un día distinto");
            }
        }
        exigirPropios(Set.of(datos.clienteId()), actual);
        if (datos.desde().isBefore(hoy)) {
            jdbc.sql(FALTANTES + """
                            INSERT INTO visita (cliente_id, fecha, estado, agregada)
                            SELECT cliente_id, fecha, 'QUITADA', FALSE FROM faltante WHERE cliente_id = :cliente
                            ON CONFLICT (cliente_id, fecha) DO UPDATE SET estado = 'QUITADA', agregada = FALSE, orden = NULL""")
                    .param("hoy", hoy).param("atras", DIAS_ATRAS).param("zona", fechas.zona().getId())
                    .param("vendedor", actual.id()).param("cliente", datos.clienteId()).update();
        } else {
            anotar(datos.clienteId(), datos.desde(), EstadoVisita.QUITADA);
        }
        if (datos.hasta() != null) {
            anotar(datos.clienteId(), datos.hasta(), EstadoVisita.PENDIENTE);
        }
        return ver(datos.desde().isBefore(hoy) ? hoy : datos.desde(), actual.id());
    }

    private void anotar(Long clienteId, LocalDate fecha, EstadoVisita estado) {
        jdbc.sql("""
                        INSERT INTO visita AS vi (cliente_id, fecha, estado, agregada) VALUES (:cliente, :fecha, :estado, :agregada)
                        ON CONFLICT (cliente_id, fecha) DO UPDATE SET estado = excluded.estado,
                            agregada = CASE WHEN excluded.estado = 'VISITADA' THEN vi.agregada ELSE excluded.agregada END,
                            orden = CASE WHEN excluded.estado = 'QUITADA' THEN NULL ELSE vi.orden END""")
                .param("cliente", clienteId).param("fecha", fecha).param("estado", estado.name())
                .param("agregada", estado == EstadoVisita.PENDIENTE).update();
    }

    private void exigirVigente(LocalDate fecha) {
        if (fecha.isBefore(fechas.hoy())) {
            throw NegocioException.invalido("No se puede cambiar la ruta de un día que ya pasó");
        }
    }

    private void exigirPropios(Collection<Long> ids, UsuarioActual actual) {
        long propios = jdbc.sql("SELECT count(*) FROM cliente WHERE id IN (:ids) AND vendedor_id = :vendedor AND activo")
                .param("ids", ids).param("vendedor", actual.id()).query(Long.class).single();
        if (propios != ids.size()) {
            throw NegocioException.conflicto("Uno de los clientes ya no está disponible. Actualizá la ruta");
        }
    }

    /** Las que no tienen ubicación van al final, en el orden en que estaban. */
    private static List<Fila> ordenar(List<Fila> paradas, Orden datos) {
        var ubicadas = paradas.stream().filter(p -> p.latitud() != null).toList();
        var origen = datos.latitud() == null || datos.longitud() == null ? null
                : new Punto(datos.latitud().doubleValue(), datos.longitud().doubleValue());
        var puntos = ubicadas.stream().map(p -> new Punto(p.latitud().doubleValue(), p.longitud().doubleValue())).toList();
        var orden = new ArrayList<Fila>();
        Cercania.ordenar(origen, puntos).forEach(i -> orden.add(ubicadas.get(i)));
        paradas.stream().filter(p -> p.latitud() == null).forEach(orden::add);
        return orden;
    }
}
