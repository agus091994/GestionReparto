package com.gestionreparto.alerta;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;

public final class AlertaDtos {

    private AlertaDtos() {
    }

    public enum Estado {
        PENDIENTE, RESUELTA
    }

    /** diferencia: lo que figuraba menos lo vendido. ajuste: el que se hizo al resolver, si hubo. */
    public record AlertaRespuesta(Long id, OffsetDateTime fecha, Long ventaId, Long clienteId, String cliente,
                                  String vendedor, Long vehiculoId, String vehiculo, Long productoId, String producto,
                                  int stockPrevio, int cantidad, int diferencia, String motivo, int stockActual,
                                  String causa, String nota, OffsetDateTime resueltaEn, String resueltaPor,
                                  Integer ajuste) {
    }

    /** ajuste: unidades a sumar (o restar, en negativo) al stock del vehículo. Null si no hace falta. */
    public record Resolver(@NotNull Causa causa, @Size(max = 250) String nota,
                           @Min(-100_000) @Max(100_000) Integer ajuste) {
    }

    public record Pendientes(long cantidad) {
    }

    public record Diferencia(Long vendedorId, String vendedor, Long productoId, String producto, long alertas,
                             long pendientes, long unidades) {
    }
}
