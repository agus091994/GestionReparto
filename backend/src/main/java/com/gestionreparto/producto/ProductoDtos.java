package com.gestionreparto.producto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;

public final class ProductoDtos {

    private ProductoDtos() {
    }

    public record CrearProducto(
            @NotBlank @Size(max = 120) String nombre,
            @Size(max = 1000) String descripcion,
            @NotNull @Positive @Digits(integer = 10, fraction = 2) BigDecimal precio) {
    }

    public record EditarProducto(@NotBlank @Size(max = 120) String nombre, @Size(max = 1000) String descripcion) {
    }

    public record CambiarPrecio(@NotNull @Positive @Digits(integer = 10, fraction = 2) BigDecimal precio) {
    }

    public record CambiarEstado(@NotNull Boolean activo) {
    }

    /** Las imágenes viajan como URL lista para usar, o null si el producto no tiene. */
    public record ProductoRespuesta(Long id, String nombre, String descripcion, BigDecimal precio, String imagen,
                                    String miniatura, boolean activo) {
        public static ProductoRespuesta de(Producto p) {
            return new ProductoRespuesta(p.getId(), p.getNombre(), p.getDescripcion(), p.getPrecio(),
                    url(p.getImagenRuta()), url(p.getMiniaturaRuta()), p.isActivo());
        }

        private static String url(String ruta) {
            return ruta == null ? null : "/api/archivos/" + ruta;
        }
    }

    public record PrecioRespuesta(BigDecimal anterior, BigDecimal nuevo, String usuario, Instant fecha) {
        static PrecioRespuesta de(HistorialPrecio h) {
            return new PrecioRespuesta(h.getAnterior(), h.getNuevo(), h.getUsuario().getNombre(), h.getFecha());
        }
    }
}
