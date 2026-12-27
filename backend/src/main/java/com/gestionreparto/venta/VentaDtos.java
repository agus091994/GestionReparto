package com.gestionreparto.venta;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.gestionreparto.cuenta.CuentaDtos.MedioPago;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

public final class VentaDtos {

    private VentaDtos() {
    }

    public record Item(@NotNull Long productoId, @NotNull @Min(1) @Max(100_000) Integer cantidad) {
    }

    /**
     * total: el que vio el vendedor. Si no coincide con el del servidor, la venta no se registra.
     * medio: obligatorio si pagó algo.
     */
    public record Cobro(
            @NotNull @Digits(integer = 12, fraction = 2) BigDecimal total,
            boolean incluirDeuda,
            @NotNull @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal pagado,
            MedioPago medio,
            boolean confirmarSinStock,
            @Size(max = 300) String motivoSinStock,
            @DecimalMin("-90") @DecimalMax("90") BigDecimal latitud,
            @DecimalMin("-180") @DecimalMax("180") BigDecimal longitud) {

        /** El GPS varía entre un intento y otro: no cuenta para saber si es la misma operación. */
        public Cobro sinUbicacion() {
            return new Cobro(total.stripTrailingZeros(), incluirDeuda, pagado.stripTrailingZeros(), medio,
                    confirmarSinStock, motivoSinStock, null, null);
        }
    }

    public record DatosVenta(@NotNull Long clienteId, @NotEmpty @Size(max = 200) List<@NotNull @Valid Item> items,
                             @NotNull @Valid Cobro cobro) {
        DatosVenta sinUbicacion() {
            return new DatosVenta(clienteId, items, cobro.sinUbicacion());
        }
    }

    public record Faltante(Long productoId, String producto, int stock, int cantidad) {
    }

    public record VentaResumen(Long id, OffsetDateTime fecha, Long clienteId, String cliente, String vendedor,
                               BigDecimal total, BigDecimal pagado, boolean fueraDeStock, OffsetDateTime anuladaEn) {
    }

    public record DatosBoleta(Long id, OffsetDateTime fecha, Long clienteId, String cliente, String telefono,
                              String vendedor, String vehiculo, Long pedidoId, BigDecimal total,
                              BigDecimal saldoAnterior, boolean incluyeDeuda, BigDecimal totalACobrar,
                              BigDecimal pagado, MedioPago medio, BigDecimal saldoPosterior, boolean fueraDeStock,
                              String motivoSinStock, BigDecimal latitud, BigDecimal longitud,
                              OffsetDateTime anuladaEn, String anuladaPor, String motivoAnulacion) {
    }

    public record Boleta(@JsonUnwrapped DatosBoleta datos, List<Linea> items) {
    }
}
