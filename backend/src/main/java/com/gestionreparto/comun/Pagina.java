package com.gestionreparto.comun;

import java.util.List;
import java.util.function.Function;
import org.springframework.data.domain.Slice;

public record Pagina<T>(List<T> items, boolean hayMas) {

    public static <E, T> Pagina<T> de(Slice<E> slice, Function<E, T> conversion) {
        return new Pagina<>(slice.getContent().stream().map(conversion).toList(), slice.hasNext());
    }
}
