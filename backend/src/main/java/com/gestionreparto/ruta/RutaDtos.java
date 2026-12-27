package com.gestionreparto.ruta;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

public final class RutaDtos {

    private RutaDtos() {
    }

    public enum EstadoVisita {
        PENDIENTE, VISITADA, QUITADA
    }

    /** Orden de lo que falta visitar. Con ordenar, se reacomoda por cercanía desde la ubicación, si vino. */
    public record Orden(@NotNull LocalDate fecha, @NotNull @Size(max = 300) List<@NotNull Long> clienteIds,
                        boolean ordenar,
                        @DecimalMin("-90") @DecimalMax("90") BigDecimal latitud,
                        @DecimalMin("-180") @DecimalMax("180") BigDecimal longitud) {
    }

    /** PENDIENTE agrega a la ruta, VISITADA lo da por visitado sin venta y QUITADA lo saca de ese día. */
    public record Marcar(@NotNull LocalDate fecha, @NotEmpty @Size(max = 300) Set<@NotNull Long> clienteIds,
                         @NotNull EstadoVisita estado) {
    }

    /** Lleva una visita que no se hizo a otro día. Sin día nuevo, la descarta. */
    public record Pasar(@NotNull Long clienteId, @NotNull LocalDate desde, LocalDate hasta) {
    }

    public record DatosDias(@NotNull Set<@NotNull @Min(1) @Max(7) Integer> dias) {
    }

    /** dias: 1 es lunes y 7 domingo. */
    public record DiasCliente(Long clienteId, String cliente, String direccion, List<Integer> dias) {
    }

    public record PedidoParada(Long id, Long clienteId, LocalDate fechaEntrega, BigDecimal total) {
    }

    /**
     * visitado: ese día compró, pagó o se lo marcó a mano (marcada). programada: le toca por sus días fijos.
     * pedidos: los pendientes de entrega hasta esa fecha.
     */
    public record Parada(Long clienteId, String cliente, String direccion, String telefono, String notas,
                         BigDecimal latitud, BigDecimal longitud, boolean programada, boolean visitado,
                         boolean marcada, Long ventaId, List<PedidoParada> pedidos) {
    }

    /** fecha: el último día en que tocaba visitarlo y no se hizo. */
    public record Atrasada(Long clienteId, String cliente, String direccion, LocalDate fecha) {
    }

    /** disponibles: clientes con pedidos pendientes hasta esa fecha que no están en la ruta. atrasadas: solo hoy. */
    public record RutaRespuesta(LocalDate fecha, List<Parada> paradas, List<Parada> disponibles,
                                List<Atrasada> atrasadas) {
    }
}
