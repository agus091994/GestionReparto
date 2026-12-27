package com.gestionreparto.venta;

import java.math.BigDecimal;
import java.util.List;

/** Renglón de un pedido o de una venta, con el nombre y el precio del momento. */
public record Linea(Long productoId, String producto, int cantidad, BigDecimal precio) {

    public static BigDecimal total(List<Linea> lineas) {
        return lineas.stream().map(l -> l.precio().multiply(BigDecimal.valueOf(l.cantidad())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
