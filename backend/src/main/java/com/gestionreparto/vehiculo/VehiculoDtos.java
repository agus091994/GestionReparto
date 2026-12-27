package com.gestionreparto.vehiculo;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.List;

public final class VehiculoDtos {

    private VehiculoDtos() {
    }

    public record DatosVehiculo(
            @NotBlank @Pattern(regexp = "[A-Za-z0-9 -]{6,10}", message = "no es una patente válida") String patente,
            @Size(max = 100) String descripcion,
            Long vendedorId) {
    }

    public record VehiculoRespuesta(Long id, String patente, String descripcion, Long vendedorId, String vendedor,
                                    boolean activo, long unidades, int productosEnNegativo) {
    }

    /** Carga, descarga y devolución van en positivo; la descarga resta. El ajuste lleva signo: suma o resta. */
    public record RegistrarMovimiento(
            @NotNull TipoMovimiento tipo,
            @NotEmpty @Size(max = 200) List<@NotNull @Valid Item> items,
            @Size(max = 300) String motivo) {
    }

    public record Item(@NotNull Long productoId, @NotNull @Min(-100_000) @Max(100_000) Integer cantidad) {
    }

    public record StockRespuesta(Long productoId, String producto, int cantidad) {
    }

    public record MiStock(String patente, List<StockRespuesta> items) {
    }

    public record MovimientoRespuesta(Long id, TipoMovimiento tipo, Long productoId, String producto, int cantidad,
                                      int stockResultante, String usuario, String motivo, Instant fecha,
                                      Long ventaId) {
    }
}
