package com.gestionreparto.transferencia;

import com.gestionreparto.comun.Pagina;
import com.gestionreparto.comun.Texto;
import com.gestionreparto.comun.errores.NegocioException;
import com.gestionreparto.comun.idempotencia.Idempotencia;
import com.gestionreparto.comun.seguridad.UsuarioActual;
import com.gestionreparto.transferencia.TransferenciaDtos.*;
import com.gestionreparto.usuario.Usuario;
import com.gestionreparto.usuario.UsuarioRepository;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Cambia el vendedor de un cliente. Historial, deuda y pedidos pendientes lo siguen porque cuelgan del cliente;
 * lo ya hecho conserva a su autor. Se bloquea siempre primero al cliente y después la transferencia.
 */
@Service
public class TransferenciaService {

    private static final int POR_PAGINA = 50;
    private static final String CONSULTA = """
            SELECT t.id, t.cliente_id, c.nombre AS cliente, t.de_id, d.nombre AS de, t.a_id, a.nombre AS a,
                   h.nombre AS hecha_por, t.motivo, t.estado, t.fecha, t.resuelta_en, r.nombre AS resuelta_por,
                   CASE WHEN t.estado = 'PENDIENTE' THEN c.direccion END AS direccion,
                   CASE WHEN t.estado = 'PENDIENTE' THEN c.saldo END AS saldo,
                   CASE WHEN t.estado = 'PENDIENTE' THEN
                       (SELECT count(*) FROM pedido p WHERE p.cliente_id = c.id AND p.estado = 'PENDIENTE')
                   END AS pedidos_pendientes
            FROM transferencia t
            JOIN cliente c ON c.id = t.cliente_id
            JOIN usuario d ON d.id = t.de_id
            JOIN usuario a ON a.id = t.a_id
            JOIN usuario h ON h.id = t.hecha_por
            LEFT JOIN usuario r ON r.id = t.resuelta_por
            """;

    /** Sin usuario va a los administradores. Sin texto, solo pide actualizar la pantalla. */
    public record Aviso(Long usuarioId, String texto) {
    }

    private record Mensaje(String texto) {
    }

    private record Fila(Long id, String nombre, Long vendedorId, boolean activo) {
    }

    private final JdbcClient jdbc;
    private final UsuarioRepository usuarios;
    private final Idempotencia idempotencia;
    private final ApplicationEventPublisher eventos;
    private final SimpMessagingTemplate mensajes;

    public TransferenciaService(JdbcClient jdbc, UsuarioRepository usuarios, Idempotencia idempotencia,
                                ApplicationEventPublisher eventos, SimpMessagingTemplate mensajes) {
        this.jdbc = jdbc;
        this.usuarios = usuarios;
        this.idempotencia = idempotencia;
        this.eventos = eventos;
        this.mensajes = mensajes;
    }

    /** El administrador pasa clientes sin esperar aceptación. O pasan todos o no pasa ninguno. */
    @Transactional
    public void transferir(Directa datos, UUID clave, UsuarioActual admin) {
        idempotencia.ejecutar(admin.id(), clave, "transferencia-directa", datos, () -> {
            var destino = destino(datos.vendedorId());
            var ids = new HashSet<>(datos.clienteIds());
            var clientes = bloquear(ids);
            if (clientes.size() != ids.size()) {
                throw NegocioException.noEncontrado("Uno de los clientes no existe");
            }
            clientes.forEach(c -> validar(c, destino));
            cancelarPendientes(ids, admin);
            for (var c : clientes) {
                jdbc.sql("""
                                INSERT INTO transferencia
                                    (cliente_id, de_id, a_id, hecha_por, motivo, estado, resuelta_en, resuelta_por, vista)
                                VALUES (:cliente, :de, :a, :admin, :motivo, 'ACEPTADA', now(), :admin, TRUE)""")
                        .param("cliente", c.id()).param("de", c.vendedorId()).param("a", destino.getId())
                        .param("admin", admin.id()).param("motivo", Texto.oNulo(datos.motivo())).update();
            }
            jdbc.sql("UPDATE cliente SET vendedor_id = :a WHERE id IN (:ids)")
                    .param("a", destino.getId()).param("ids", ids).update();

            avisar(destino.getId(), "El administrador te pasó " + (clientes.size() == 1
                    ? "a " + clientes.getFirst().nombre() : clientes.size() + " clientes"));
            clientes.stream().collect(Collectors.groupingBy(Fila::vendedorId)).forEach((anterior, suyos) ->
                    avisar(anterior, "El administrador le pasó a " + destino.getNombre() + " " + (suyos.size() == 1
                            ? "tu cliente " + suyos.getFirst().nombre() : suyos.size() + " de tus clientes")));
            return null;
        });
    }

    /** El vendedor ofrece un cliente propio. Sigue siendo suyo hasta que el otro lo acepte. */
    @Transactional
    public TransferenciaRespuesta solicitar(Solicitud datos, UUID clave, UsuarioActual actual) {
        var id = idempotencia.ejecutar(actual.id(), clave, "transferencia", datos, () -> {
            var destino = destino(datos.vendedorId());
            var cliente = bloquear(List.of(datos.clienteId())).stream()
                    .filter(c -> c.activo() && c.vendedorId().equals(actual.id())).findFirst()
                    .orElseThrow(() -> NegocioException.noEncontrado("El cliente no existe"));
            validar(cliente, destino);
            boolean pendiente = jdbc.sql("SELECT EXISTS (SELECT 1 FROM transferencia WHERE cliente_id = ? AND estado = 'PENDIENTE')")
                    .param(cliente.id()).query(Boolean.class).single();
            if (pendiente) {
                throw NegocioException.conflicto("Este cliente ya tiene una transferencia esperando respuesta. Cancelala antes de pedir otra");
            }
            var nueva = jdbc.sql("""
                            INSERT INTO transferencia (cliente_id, de_id, a_id, hecha_por, motivo, estado, vista)
                            VALUES (:cliente, :de, :a, :de, :motivo, 'PENDIENTE', FALSE) RETURNING id""")
                    .param("cliente", cliente.id()).param("de", actual.id()).param("a", destino.getId())
                    .param("motivo", Texto.oNulo(datos.motivo())).query(Long.class).single();
            avisar(destino.getId(), actual.nombre() + " te quiere pasar a " + cliente.nombre());
            avisar(null, actual.nombre() + " pidió pasarle " + cliente.nombre() + " a " + destino.getNombre());
            return nueva;
        });
        return ver(id);
    }

    @Transactional
    public TransferenciaRespuesta aceptar(Long id, UsuarioActual actual) {
        var t = bloquearPendiente(id, actual, false);
        var cliente = bloquear(List.of(t.clienteId())).getFirst();
        if (!cliente.activo() || !cliente.vendedorId().equals(t.deId())) {
            throw NegocioException.conflicto("El cliente ya no está disponible");
        }
        cerrar(t, Estado.ACEPTADA, actual);
        jdbc.sql("UPDATE cliente SET vendedor_id = ? WHERE id = ?").params(t.aId(), t.clienteId()).update();
        avisar(t.deId(), actual.nombre() + " aceptó a " + t.cliente());
        avisar(null, actual.nombre() + " aceptó a " + t.cliente() + ", que era de " + t.de());
        return ver(id);
    }

    @Transactional
    public TransferenciaRespuesta rechazar(Long id, UsuarioActual actual) {
        var t = bloquearPendiente(id, actual, false);
        cerrar(t, Estado.RECHAZADA, actual);
        avisar(t.deId(), actual.nombre() + " no aceptó a " + t.cliente() + ". Sigue siendo tuyo");
        avisar(null, actual.nombre() + " no aceptó a " + t.cliente() + ", que sigue con " + t.de());
        return ver(id);
    }

    /** La cancela quien la pidió o un administrador. */
    @Transactional
    public TransferenciaRespuesta cancelar(Long id, UsuarioActual actual) {
        var t = bloquearPendiente(id, actual, true);
        cerrar(t, Estado.CANCELADA, actual);
        var texto = (actual.esAdmin() ? "El administrador" : actual.nombre()) + " canceló el pase de " + t.cliente();
        avisar(t.aId(), texto);
        avisar(null, actual.esAdmin() ? null : texto);
        if (actual.esAdmin()) {
            avisar(t.deId(), texto);
        }
        return ver(id);
    }

    @Transactional(readOnly = true)
    public Pagina<TransferenciaRespuesta> listar(Long clienteId, int pagina, UsuarioActual actual) {
        return Pagina.recortar(jdbc.sql(CONSULTA + """
                        WHERE (CAST(:usuario AS BIGINT) IS NULL OR t.de_id = :usuario OR t.a_id = :usuario)
                          AND (CAST(:cliente AS BIGINT) IS NULL OR t.cliente_id = :cliente)
                        ORDER BY (t.estado = 'PENDIENTE') DESC, t.id DESC LIMIT :limite OFFSET :salto""")
                .param("usuario", actual.esAdmin() ? null : actual.id()).param("cliente", clienteId)
                .param("limite", POR_PAGINA + 1).param("salto", (long) Math.max(pagina, 0) * POR_PAGINA)
                .query(TransferenciaRespuesta.class).list(), POR_PAGINA);
    }

    /** Las que esperan respuesta, donde participa el vendedor o todas. */
    @Transactional(readOnly = true)
    public List<TransferenciaRespuesta> pendientesDe(Long vendedorId) {
        return jdbc.sql(CONSULTA + """
                        WHERE t.estado = 'PENDIENTE'
                          AND (CAST(:vendedor AS BIGINT) IS NULL OR t.de_id = :vendedor OR t.a_id = :vendedor)
                        ORDER BY t.id DESC LIMIT :limite""")
                .param("vendedor", vendedorId).param("limite", POR_PAGINA).query(TransferenciaRespuesta.class).list();
    }

    /** Lo que espera respuesta del vendedor, o lo que ningún administrador vio todavía. */
    @Transactional(readOnly = true)
    public Avisos avisos(UsuarioActual actual) {
        var consulta = actual.esAdmin()
                ? jdbc.sql("SELECT count(*) FROM transferencia WHERE NOT vista")
                : jdbc.sql("SELECT count(*) FROM transferencia WHERE a_id = ? AND estado = 'PENDIENTE'").param(actual.id());
        return new Avisos(consulta.query(Long.class).single());
    }

    @Transactional
    public void marcarVistas() {
        if (jdbc.sql("UPDATE transferencia SET vista = TRUE WHERE NOT vista").update() > 0) {
            avisar(null, null);
        }
    }

    @TransactionalEventListener
    void enviar(Aviso aviso) {
        var mensaje = new Mensaje(aviso.texto());
        if (aviso.usuarioId() == null) {
            mensajes.convertAndSend("/topic/admin/transferencias", mensaje);
        } else {
            mensajes.convertAndSendToUser(aviso.usuarioId().toString(), "/queue/transferencias", mensaje);
        }
    }

    private void avisar(Long usuarioId, String texto) {
        eventos.publishEvent(new Aviso(usuarioId, texto));
    }

    private Usuario destino(Long vendedorId) {
        return usuarios.vendedorActivo(vendedorId)
                .orElseThrow(() -> NegocioException.invalido("El vendedor elegido no está disponible"));
    }

    /** Siempre en orden de id, para que dos transferencias a la vez no se traben. */
    private List<Fila> bloquear(Collection<Long> clienteIds) {
        return jdbc.sql("SELECT id, nombre, vendedor_id, activo FROM cliente WHERE id IN (:ids) ORDER BY id FOR UPDATE")
                .param("ids", clienteIds).query(Fila.class).list();
    }

    private static void validar(Fila cliente, Usuario destino) {
        if (!cliente.activo()) {
            throw NegocioException.conflicto(cliente.nombre() + " está dado de baja");
        }
        if (cliente.vendedorId().equals(destino.getId())) {
            throw NegocioException.conflicto(cliente.nombre() + " ya es de " + destino.getNombre());
        }
    }

    private void cancelarPendientes(Collection<Long> clienteIds, UsuarioActual admin) {
        record Cancelada(Long aId, String cliente) {
        }
        jdbc.sql("""
                        UPDATE transferencia t SET estado = 'CANCELADA', resuelta_en = now(), resuelta_por = :admin
                        FROM cliente c WHERE c.id = t.cliente_id AND t.estado = 'PENDIENTE' AND t.cliente_id IN (:ids)
                        RETURNING t.a_id, c.nombre AS cliente""")
                .param("admin", admin.id()).param("ids", clienteIds).query(Cancelada.class).list()
                .forEach(c -> avisar(c.aId(), "El administrador canceló el pase de " + c.cliente()));
    }

    /** Una transferencia de otros da "no existe", igual que un cliente ajeno. */
    private TransferenciaRespuesta bloquearPendiente(Long id, UsuarioActual actual, boolean comoOrigen) {
        var t = buscar(id).filter(x -> comoOrigen ? actual.esAdmin() || x.deId().equals(actual.id()) : x.aId().equals(actual.id()))
                .orElseThrow(TransferenciaService::noExiste);
        bloquear(List.of(t.clienteId()));
        var estado = jdbc.sql("SELECT estado FROM transferencia WHERE id = ? FOR UPDATE").param(id)
                .query(String.class).single();
        if (!estado.equals(Estado.PENDIENTE.name())) {
            throw NegocioException.conflicto("Esta transferencia ya está " + estado.toLowerCase());
        }
        return t;
    }

    private void cerrar(TransferenciaRespuesta t, Estado estado, UsuarioActual actual) {
        jdbc.sql("UPDATE transferencia SET estado = ?, resuelta_en = now(), resuelta_por = ?, vista = ? WHERE id = ?")
                .params(estado.name(), actual.id(), actual.esAdmin(), t.id()).update();
        avisar(actual.id(), null);
    }

    private TransferenciaRespuesta ver(Long id) {
        return buscar(id).orElseThrow(TransferenciaService::noExiste);
    }

    private Optional<TransferenciaRespuesta> buscar(Long id) {
        return jdbc.sql(CONSULTA + "WHERE t.id = ?").param(id).query(TransferenciaRespuesta.class).optional();
    }

    private static NegocioException noExiste() {
        return NegocioException.noEncontrado("La transferencia no existe");
    }
}
