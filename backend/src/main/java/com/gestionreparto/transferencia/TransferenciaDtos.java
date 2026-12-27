package com.gestionreparto.transferencia;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

public final class TransferenciaDtos {

    private TransferenciaDtos() {
    }

    public enum Estado {
        PENDIENTE, ACEPTADA, RECHAZADA, CANCELADA
    }

    public record Directa(@NotEmpty @Size(max = 500) List<@NotNull Long> clienteIds, @NotNull Long vendedorId,
                          @Size(max = 300) String motivo) {
    }

    public record Solicitud(@NotNull Long clienteId, @NotNull Long vendedorId, @Size(max = 300) String motivo) {
    }

    /** Dirección, saldo y pedidos van solo mientras está pendiente, para que quien recibe pueda decidir. */
    public record TransferenciaRespuesta(Long id, Long clienteId, String cliente, Long deId, String de, Long aId,
                                         String a, String hechaPor, String motivo, Estado estado, OffsetDateTime fecha,
                                         OffsetDateTime resueltaEn, String resueltaPor, String direccion,
                                         BigDecimal saldo, Integer pedidosPendientes) {
    }

    public record Avisos(long cantidad) {
    }
}
