package com.gestionreparto.pedido;

import com.gestionreparto.venta.Linea;
import com.gestionreparto.venta.VentaDtos.Item;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

public final class PedidoDtos {

    private PedidoDtos() {
    }

    public enum EstadoPedido {
        PENDIENTE, ENTREGADO, CANCELADO
    }

    public record CrearPedido(@NotNull Long clienteId, @NotNull LocalDate fechaEntrega,
                              @NotEmpty @Size(max = 200) List<@NotNull @Valid Item> items) {
    }

    public record EditarPedido(@NotNull LocalDate fechaEntrega,
                               @NotEmpty @Size(max = 200) List<@NotNull @Valid Item> items) {
    }

    /** ventaId: la boleta vigente, si ya se entregó. */
    public record PedidoResumen(Long id, OffsetDateTime creadoEn, LocalDate fechaEntrega, EstadoPedido estado,
                                BigDecimal total, Long clienteId, String cliente, String direccion, String telefono,
                                String creadoPor, String entregadoPor, Long ventaId) {
    }

    public record PedidoRespuesta(@JsonUnwrapped PedidoResumen datos, List<Linea> items) {
    }
}
