package com.gestionreparto.ruta;

import com.gestionreparto.cliente.ClienteService;
import com.gestionreparto.comun.Fechas;
import com.gestionreparto.comun.errores.NegocioException;
import com.gestionreparto.comun.seguridad.UsuarioActual;
import com.gestionreparto.ruta.RutaDtos.*;
import java.util.Arrays;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Qué días de la semana se visita a cada cliente. */
@Service
@Transactional
public class DiasVisitaService {

    private final JdbcClient jdbc;
    private final ClienteService clientes;
    private final Fechas fechas;

    public DiasVisitaService(JdbcClient jdbc, ClienteService clientes, Fechas fechas) {
        this.jdbc = jdbc;
        this.clientes = clientes;
        this.fechas = fechas;
    }

    @Transactional(readOnly = true)
    public List<DiasCliente> listar(Long vendedorId, Long clienteId, UsuarioActual actual) {
        if (actual.esAdmin() && vendedorId == null && clienteId == null) {
            throw NegocioException.invalido("Elegí un vendedor");
        }
        return jdbc.sql("""
                        SELECT c.id, c.nombre, c.direccion, string_agg(d.dia::text, ',' ORDER BY d.dia) AS dias
                        FROM cliente c LEFT JOIN dia_visita d ON d.cliente_id = c.id
                        WHERE c.activo AND (CAST(:vendedor AS BIGINT) IS NULL OR c.vendedor_id = :vendedor)
                          AND (CAST(:cliente AS BIGINT) IS NULL OR c.id = :cliente)
                        GROUP BY c.id ORDER BY lower(c.nombre), c.id""")
                .param("vendedor", actual.esAdmin() ? vendedorId : actual.id()).param("cliente", clienteId)
                .query((rs, i) -> new DiasCliente(rs.getLong("id"), rs.getString("nombre"), rs.getString("direccion"),
                        rs.getString("dias") == null ? List.of()
                                : Arrays.stream(rs.getString("dias").split(",")).map(Integer::valueOf).toList()))
                .list();
    }

    /** Un día que ya estaba conserva desde cuándo rige; uno nuevo cuenta a partir de hoy. */
    public DiasCliente guardar(Long clienteId, DatosDias datos, UsuarioActual actual) {
        clientes.bloquearParaOperar(clienteId, actual);
        var dias = datos.dias();
        jdbc.sql("DELETE FROM dia_visita WHERE cliente_id = :cliente AND dia NOT IN (:dias)")
                .param("cliente", clienteId).param("dias", dias.isEmpty() ? List.of(0) : dias).update();
        for (int dia : dias) {
            jdbc.sql("INSERT INTO dia_visita (cliente_id, dia, desde) VALUES (?, ?, ?) ON CONFLICT DO NOTHING")
                    .params(clienteId, dia, fechas.hoy()).update();
        }
        return listar(null, clienteId, actual).getFirst();
    }
}
