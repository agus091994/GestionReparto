package com.gestionreparto.ruta;

import com.gestionreparto.pedido.PedidoDtos.EstadoPedido;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public final class RutaDtos {

    private RutaDtos() {
    }

    /**
     * pedidoIds: lo que falta entregar, en orden. Con ordenar, se reacomoda por cercanía desde la ubicación,
     * si vino.
     */
    public record DatosRuta(@NotNull LocalDate fecha, @NotNull @Size(max = 100) List<@NotNull Long> pedidoIds,
                            boolean ordenar,
                            @DecimalMin("-90") @DecimalMax("90") BigDecimal latitud,
                            @DecimalMin("-180") @DecimalMax("180") BigDecimal longitud) {
    }

    public record Parada(Long pedidoId, EstadoPedido estado, LocalDate fechaEntrega, BigDecimal total, Long clienteId,
                         String cliente, String direccion, String telefono, String notas, BigDecimal latitud,
                         BigDecimal longitud, Long ventaId) {
    }

    /** disponibles: pedidos pendientes hasta esa fecha que no están en la ruta. */
    public record RutaRespuesta(LocalDate fecha, List<Parada> paradas, List<Parada> disponibles) {
    }
}
