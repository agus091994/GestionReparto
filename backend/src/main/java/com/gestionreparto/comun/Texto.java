package com.gestionreparto.comun;

import java.text.Normalizer;
import java.util.Locale;

public final class Texto {

    private Texto() {
    }

    /** Minúsculas y sin tildes, para buscar "jose" y encontrar "José". */
    public static String normalizar(String texto) {
        return Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT).strip();
    }

    /** Patrón LIKE con '!' como escape: un % escrito por el usuario se busca literal. */
    public static String patron(String texto) {
        return "%" + texto.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
    }

    public static String oNulo(String texto) {
        return texto == null || texto.isBlank() ? null : texto.strip();
    }
}
