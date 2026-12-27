package com.gestionreparto.cuenta;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

public final class CuentaDtos {

    private CuentaDtos() {
    }

    public enum TipoCuenta {
        VENTA, PAGO, ANULACION_VENTA, ANULACION_PAGO
    }

    public record DatosPago(
            @NotNull Long clienteId,
            @NotNull @Positive @Digits(integer = 10, fraction = 2) BigDecimal importe,
            @DecimalMin("-90") @DecimalMax("90") BigDecimal latitud,
            @DecimalMin("-180") @DecimalMax("180") BigDecimal longitud) {

        /** El GPS varía entre un intento y otro: no cuenta para saber si es la misma operación. */
        DatosPago sinUbicacion() {
            return new DatosPago(clienteId, importe.stripTrailingZeros(), null, null);
        }
    }

    public record PagoRespuesta(Long id, OffsetDateTime fecha, Long clienteId, String cliente, String vendedor,
                                Long ventaId, BigDecimal importe, OffsetDateTime anuladoEn, String motivoAnulacion) {
    }

    /** Importe positivo: aumenta la deuda. Negativo: la baja. */
    public record MovimientoCuenta(Long id, OffsetDateTime fecha, TipoCuenta tipo, BigDecimal importe,
                                   BigDecimal saldoResultante, Long ventaId, Long pagoId, String usuario) {
    }

    public enum TipoHistorial {
        PEDIDO, VENTA, PAGO
    }

    /** estado: el del pedido, o ANULADO si la venta o el pago se anularon. pagado: solo en ventas. */
    public record Historial(TipoHistorial tipo, Long id, OffsetDateTime fecha, BigDecimal importe, BigDecimal pagado,
                            String vendedor, String estado) {
    }

    public record Deudor(Long id, String nombre, String telefono, String vendedor, BigDecimal saldo) {
    }

    public record Deudores(BigDecimal total, List<Deudor> clientes) {
    }
}
