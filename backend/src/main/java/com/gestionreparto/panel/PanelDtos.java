package com.gestionreparto.panel;

import com.gestionreparto.alerta.AlertaDtos.AlertaRespuesta;
import com.gestionreparto.cuenta.CuentaDtos.ControlDia;
import com.gestionreparto.transferencia.TransferenciaDtos.TransferenciaRespuesta;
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
     * Lo vendido y cobrado es del día, sin lo anulado. La deuda, las alertas, las transferencias y el stock son
     * los de este momento. alertas trae solo las últimas de las pendientes.
     */
    public record Panel(LocalDate fecha, long cantidadVentas, BigDecimal vendido, BigDecimal cobrado,
                        BigDecimal deudaTotal, long clientesConDeuda, long alertasPendientes,
                        List<VentaResumen> ultimasVentas, List<Actividad> vendedores, List<StockVehiculo> vehiculos,
                        List<AlertaRespuesta> alertas, List<TransferenciaRespuesta> transferencias,
                        ControlDia control) {
    }

    /**
     * La visita es la última venta o cobro del día. Latitud y longitud son las del equipo del vendedor; sin
     * ellas queda la dirección del cliente. El vehículo y las alertas pendientes son los de este momento.
     */
    public record Actividad(Long vendedorId, String vendedor, long ventas, BigDecimal vendido, BigDecimal cobrado,
                            Long clienteId, String cliente, String direccion, OffsetDateTime visita,
                            BigDecimal latitud, BigDecimal longitud, String vehiculo, long alertas) {
    }

    public record StockVehiculo(Long id, String patente, String descripcion, String vendedor,
                                List<StockRespuesta> items) {
    }
}
