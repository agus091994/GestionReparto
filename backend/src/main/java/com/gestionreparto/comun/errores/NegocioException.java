package com.gestionreparto.comun.errores;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;

/** Error esperable cuyo mensaje se le puede mostrar al usuario. */
public class NegocioException extends RuntimeException {

    private final HttpStatus estado;
    private final Map<String, Object> datos = new LinkedHashMap<>();

    public NegocioException(HttpStatus estado, String mensaje) {
        super(mensaje);
        this.estado = estado;
    }

    public static NegocioException invalido(String mensaje) {
        return new NegocioException(HttpStatus.BAD_REQUEST, mensaje);
    }

    public static NegocioException noAutenticado(String mensaje) {
        return new NegocioException(HttpStatus.UNAUTHORIZED, mensaje);
    }

    public static NegocioException noEncontrado(String mensaje) {
        return new NegocioException(HttpStatus.NOT_FOUND, mensaje);
    }

    public static NegocioException conflicto(String mensaje) {
        return new NegocioException(HttpStatus.CONFLICT, mensaje);
    }

    /** Agrega un dato que la pantalla necesita para reaccionar al error. */
    public NegocioException con(String nombre, Object valor) {
        datos.put(nombre, valor);
        return this;
    }

    public Map<String, Object> getDatos() {
        return datos;
    }

    public HttpStatus getEstado() {
        return estado;
    }
}
