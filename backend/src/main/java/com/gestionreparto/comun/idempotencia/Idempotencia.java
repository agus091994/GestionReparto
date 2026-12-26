package com.gestionreparto.comun.idempotencia;

import com.gestionreparto.comun.Texto;
import com.gestionreparto.comun.errores.NegocioException;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * Permite reintentar una operación sin duplicarla. La clave se guarda en la misma transacción que la
 * operación: si algo falla, no queda registrada y se puede volver a intentar.
 */
@Component
public class Idempotencia {

    private final JdbcClient jdbc;
    private final JsonMapper json;

    public Idempotencia(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    /** Devuelve el id que produjo la operación, ejecutada ahora o en un intento anterior. */
    @Transactional(propagation = Propagation.MANDATORY)
    public Long ejecutar(Long usuarioId, UUID clave, String operacion, Object datos, Supplier<Long> accion) {
        var huella = Texto.sha256(operacion + json.writeValueAsString(datos));
        // Si otro pedido con la misma clave está en curso, el INSERT espera a que termine
        var nueva = jdbc.sql("""
                        INSERT INTO idempotencia (usuario_id, clave, huella) VALUES (?, ?, ?)
                        ON CONFLICT DO NOTHING""")
                .params(usuarioId, clave, huella).update() == 1;
        if (!nueva) {
            record Previa(String huella, Long resultadoId) {
            }
            var previa = jdbc.sql("SELECT huella, resultado_id FROM idempotencia WHERE usuario_id = ? AND clave = ?")
                    .params(usuarioId, clave).query(Previa.class).single();
            if (!previa.huella().equals(huella)) {
                throw NegocioException.conflicto(
                        "Esta operación ya se registró con otros datos. Revisala antes de repetirla");
            }
            return previa.resultadoId();
        }
        var resultado = accion.get();
        jdbc.sql("UPDATE idempotencia SET resultado_id = ? WHERE usuario_id = ? AND clave = ?")
                .params(resultado, usuarioId, clave).update();
        return resultado;
    }
}
