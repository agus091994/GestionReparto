package com.gestionreparto.cliente;

import com.gestionreparto.comun.errores.NegocioException;

/** Teléfonos en formato internacional, solo dígitos, como los pide wa.me. */
public final class Telefono {

    private Telefono() {
    }

    public static String normalizar(String ingresado) {
        var texto = ingresado.strip();
        var digitos = texto.replaceAll("[\\s().+-]", "");
        if (digitos.startsWith("54")) {
            // 549 + área + número suman 13. Con un 0 o un 15 de más, no da.
            if (!digitos.matches("549[1-9]\\d{9}")) {
                throw invalido();
            }
            return digitos;
        }
        // De otro país: se exige el + para no confundirlo con un número local
        if (!texto.startsWith("+") || !digitos.matches("[1-9]\\d{7,14}")) {
            throw invalido();
        }
        return digitos;
    }

    private static NegocioException invalido() {
        return NegocioException.invalido(
                "Teléfono no válido. Usá 549 + área + número, sin 0 ni 15. Ejemplo: 5491155551234");
    }
}
