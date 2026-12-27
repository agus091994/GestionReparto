package com.gestionreparto.panel;

import com.gestionreparto.vehiculo.VehiculoDtos.StockRespuesta;
import com.gestionreparto.venta.VentaDtos.VentaResumen;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

public final class PanelDtos {

    private PanelDtos() {
    }

    /**
     * Lo vendido y cobrado es del día, sin lo anulado. La deuda, las alertas y el stock son los de este momento.
     */
    public record Panel(LocalDate fecha, long cantidadVentas, BigDecimal vendido, BigDecimal cobrado,
                        BigDecimal deudaTotal, long alertasPendientes, List<VentaResumen> ultimasVentas,
                        List<Actividad> vendedores, List<StockVehiculo> vehiculos) {
    }

    /**
     * La visita es la última venta o cobro del día. Latitud y longitud son las del equipo del vendedor; sin
     * ellas queda la dirección del cliente.
     */
    public record Actividad(Long vendedorId, String vendedor, long ventas, BigDecimal vendido, BigDecimal cobrado,
                            Long clienteId, String cliente, String direccion, OffsetDateTime visita,
                            BigDecimal latitud, BigDecimal longitud) {
    }

    public record StockVehiculo(Long id, String patente, String vendedor, List<StockRespuesta> items) {
    }
}
