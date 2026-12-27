package com.gestionreparto.ruta;

import com.gestionreparto.comun.Fechas;
import com.gestionreparto.comun.errores.NegocioException;
import com.gestionreparto.comun.seguridad.UsuarioActual;
import com.gestionreparto.ruta.Cercania.Punto;
import com.gestionreparto.ruta.RutaDtos.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Cada vendedor tiene una ruta por día. Lo ya entregado queda al principio y no se reordena. */
@Service
@Transactional
public class RutaService {

    private static final String PARADA = """
            SELECT p.id AS pedido_id, p.estado, p.fecha_entrega, p.total, p.cliente_id, c.nombre AS cliente, c.direccion,
                   c.telefono, c.notas, c.latitud, c.longitud, v.id AS venta_id
            FROM pedido p
            JOIN cliente c ON c.id = p.cliente_id
            LEFT JOIN venta v ON v.pedido_id = p.id AND v.anulada_en IS NULL
            """;
    /** Deja afuera lo cancelado y lo de clientes que pasaron a otro vendedor. */
    private static final String VIGENTE = """
            ((p.estado = 'PENDIENTE' AND c.vendedor_id = :vendedor)
              OR (p.estado = 'ENTREGADO' AND p.entregado_por = :vendedor))
            """;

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
        var paradas = paradas(fecha, vendedorId);
        var disponibles = jdbc.sql(PARADA + """
                        WHERE p.estado = 'PENDIENTE' AND c.vendedor_id = :vendedor AND p.fecha_entrega <= :fecha
                          AND NOT EXISTS (SELECT 1 FROM ruta_parada rp JOIN ruta r ON r.id = rp.ruta_id
                                          WHERE rp.pedido_id = p.id AND r.vendedor_id = :vendedor AND r.fecha = :fecha)
                        ORDER BY p.fecha_entrega, p.id""")
                .param("vendedor", vendedorId).param("fecha", fecha).query(Parada.class).list();
        return new RutaRespuesta(fecha, paradas, disponibles);
    }

    private List<Parada> paradas(LocalDate fecha, Long vendedorId) {
        return jdbc.sql(PARADA + """
                        JOIN ruta_parada rp ON rp.pedido_id = p.id
                        JOIN ruta r ON r.id = rp.ruta_id
                        WHERE r.vendedor_id = :vendedor AND r.fecha = :fecha AND\s""" + VIGENTE + """
                        ORDER BY (p.estado = 'PENDIENTE'), rp.orden""")
                .param("vendedor", vendedorId).param("fecha", fecha).query(Parada.class).list();
    }

    /** Reemplaza lo que falta entregar. Repetir el mismo pedido deja la misma ruta. */
    public RutaRespuesta guardar(DatosRuta datos, UsuarioActual actual) {
        if (datos.fecha().isBefore(fechas.hoy())) {
            throw NegocioException.invalido("No se puede cambiar la ruta de un día que ya pasó");
        }
        if (new HashSet<>(datos.pedidoIds()).size() != datos.pedidoIds().size()) {
            throw NegocioException.invalido("Hay un pedido repetido");
        }
        // El UPDATE bloquea la ruta: dos pantallas guardando a la vez no mezclan sus paradas
        var rutaId = jdbc.sql("""
                        INSERT INTO ruta (vendedor_id, fecha) VALUES (?, ?)
                        ON CONFLICT (vendedor_id, fecha) DO UPDATE SET fecha = excluded.fecha RETURNING id""")
                .params(actual.id(), datos.fecha()).query(Long.class).single();

        var entregadas = paradas(datos.fecha(), actual.id()).stream()
                .filter(p -> p.ventaId() != null).map(Parada::pedidoId).toList();
        var orden = new ArrayList<>(entregadas);
        // Una pantalla vieja puede mandar algo que ya se entregó: se ignora
        pendientes(datos.pedidoIds().stream().filter(id -> !entregadas.contains(id)).toList(), datos, actual)
                .forEach(p -> orden.add(p.pedidoId()));

        jdbc.sql("DELETE FROM ruta_parada WHERE ruta_id = ?").param(rutaId).update();
        for (int i = 0; i < orden.size(); i++) {
            jdbc.sql("INSERT INTO ruta_parada (ruta_id, pedido_id, orden) VALUES (?, ?, ?)")
                    .params(rutaId, orden.get(i), i + 1).update();
        }
        return ver(datos.fecha(), actual.id());
    }

    private List<Parada> pendientes(List<Long> ids, DatosRuta datos, UsuarioActual actual) {
        if (ids.isEmpty()) {
            return List.of();
        }
        var porId = jdbc.sql(PARADA + "WHERE p.id IN (:ids) AND p.estado = 'PENDIENTE' AND c.vendedor_id = :vendedor")
                .param("ids", ids).param("vendedor", actual.id()).query(Parada.class).list().stream()
                .collect(Collectors.toMap(Parada::pedidoId, Function.identity()));
        if (porId.size() != ids.size()) {
            throw NegocioException.conflicto("Uno de los pedidos ya no está disponible. Actualizá la ruta");
        }
        var paradas = ids.stream().map(porId::get).toList();
        return datos.ordenar() ? ordenar(paradas, datos) : paradas;
    }

    /** Las que no tienen ubicación van al final, en el orden en que estaban. */
    private static List<Parada> ordenar(List<Parada> paradas, DatosRuta datos) {
        var ubicadas = paradas.stream().filter(p -> p.latitud() != null).toList();
        var origen = datos.latitud() == null || datos.longitud() == null ? null
                : new Punto(datos.latitud().doubleValue(), datos.longitud().doubleValue());
        var puntos = ubicadas.stream().map(p -> new Punto(p.latitud().doubleValue(), p.longitud().doubleValue())).toList();
        var orden = new ArrayList<Parada>();
        Cercania.ordenar(origen, puntos).forEach(i -> orden.add(ubicadas.get(i)));
        paradas.stream().filter(p -> p.latitud() == null).forEach(orden::add);
        return orden;
    }
}
