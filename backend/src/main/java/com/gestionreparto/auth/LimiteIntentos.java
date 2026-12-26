package com.gestionreparto.auth;

import com.gestionreparto.comun.errores.NegocioException;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/** Frena la prueba de contraseñas: 5 fallos por email e IP bloquean 15 minutos. Vive en memoria. */
@Component
public class LimiteIntentos {

    private static final int MAXIMO = 5;
    private static final Duration VENTANA = Duration.ofMinutes(15);

    private record Fallos(int cantidad, Instant hasta) {
    }

    private final Map<String, Fallos> fallos = new ConcurrentHashMap<>();

    void verificar(String clave) {
        var f = fallos.get(clave);
        if (f != null && f.cantidad() >= MAXIMO && f.hasta().isAfter(Instant.now())) {
            throw new NegocioException(HttpStatus.TOO_MANY_REQUESTS, "Demasiados intentos. Probá de nuevo en 15 minutos");
        }
    }

    void registrarFallo(String clave) {
        var ahora = Instant.now();
        fallos.values().removeIf(f -> f.hasta().isBefore(ahora));
        fallos.merge(clave, new Fallos(1, ahora.plus(VENTANA)),
                (previo, nuevo) -> new Fallos(previo.cantidad() + 1, nuevo.hasta()));
    }

    void limpiar(String clave) {
        fallos.remove(clave);
    }
}
