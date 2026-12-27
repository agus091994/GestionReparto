package com.gestionreparto.comun;

import java.util.List;
import java.util.function.Function;
import org.springframework.data.domain.Slice;

public record Pagina<T>(List<T> items, boolean hayMas) {

    /** Para consultas que piden una fila de más para saber si hay otra página. */
    public static <T> Pagina<T> recortar(List<T> filas, int porPagina) {
        boolean hayMas = filas.size() > porPagina;
        return new Pagina<>(hayMas ? filas.subList(0, porPagina) : filas, hayMas);
    }

    public static <E, T> Pagina<T> de(Slice<E> slice, Function<E, T> conversion) {
        return new Pagina<>(slice.getContent().stream().map(conversion).toList(), slice.hasNext());
    }
}
