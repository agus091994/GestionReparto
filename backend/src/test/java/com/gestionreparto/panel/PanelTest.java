package com.gestionreparto.panel;

import com.gestionreparto.PruebaIntegracion;
import com.gestionreparto.cliente.Cliente;
import com.gestionreparto.cliente.ClienteRepository;
import com.gestionreparto.producto.Producto;
import com.gestionreparto.producto.ProductoRepository;
import com.gestionreparto.usuario.Rol;
import com.gestionreparto.usuario.Usuario;
import com.gestionreparto.vehiculo.Vehiculo;
import com.gestionreparto.vehiculo.VehiculoRepository;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Beto y Caro tienen un cliente y un vehículo con 10 sodas cada uno. La soda vale 10. */
class PanelTest extends PruebaIntegracion {

    @Autowired ClienteRepository clientes;
    @Autowired ProductoRepository productos;
    @Autowired VehiculoRepository vehiculos;

    private Usuario caro;
    private String tBeto;
    private String tCaro;
    private String tAdmin;
    private Long soda;
    private Long kiosco;
    private Long bar;

    @BeforeEach
    void preparar() throws Exception {
        caro = crearUsuario("Caro", "caro-p@test.com", Rol.VENDEDOR);
        tBeto = token(vendedor);
        tCaro = token(caro);
        tAdmin = token(admin);
        soda = productos.save(new Producto("Soda", null, BigDecimal.TEN)).getId();
        for (var v : new Usuario[]{vendedor, caro}) {
            var id = vehiculos.save(new Vehiculo(v == caro ? "CC333CC" : "BB222BB", v == caro ? null : "Furgón 02", v)).getId();
            jdbc.update("INSERT INTO stock_vehiculo VALUES (?, ?, 10)", id, soda);
        }
        kiosco = cliente("Kiosco", vendedor);
        bar = cliente("Bar", caro);
    }

    @Test
    void sumaElDiaSinLoAnulado() throws Exception {
        vender(tBeto, kiosco, 3, 10);
        vender(tCaro, bar, 2, 0);
        vender(tCaro, bar, 1, 10);
        pagar(tBeto, kiosco, 5);
        mvc.perform(con(tAdmin, post("/api/ventas/3/anular"), "{\"motivo\":\"Error\"}")).andExpect(status().isOk());
        panel("").andExpect(jsonPath("$.cantidadVentas").value(2)).andExpect(jsonPath("$.vendido").value(50))
                .andExpect(jsonPath("$.cobrado").value(15)).andExpect(jsonPath("$.deudaTotal").value(35))
                .andExpect(jsonPath("$.clientesConDeuda").value(2))
                .andExpect(jsonPath("$.ultimasVentas", hasSize(3))).andExpect(jsonPath("$.ultimasVentas[0].id").value(3))
                .andExpect(jsonPath("$.ultimasVentas[0].anuladaEn").isNotEmpty());

        panel("?vendedor=" + caro.getId()).andExpect(jsonPath("$.vendido").value(20)).andExpect(jsonPath("$.cobrado").value(0))
                .andExpect(jsonPath("$.deudaTotal").value(20)).andExpect(jsonPath("$.vendedores", hasSize(1)))
                .andExpect(jsonPath("$.vehiculos", hasSize(1))).andExpect(jsonPath("$.vehiculos[0].patente").value("CC333CC"));
    }

    @Test
    void cadaDiaMuestraLoSuyo() throws Exception {
        vender(tBeto, kiosco, 1, 10);
        jdbc.update("UPDATE venta SET fecha = '2026-03-10T23:30:00-03:00'"); // en UTC ya es el 11
        jdbc.update("UPDATE pago SET fecha = '2026-03-10T23:30:00-03:00'");
        panel("?fecha=2026-03-10").andExpect(jsonPath("$.vendido").value(10)).andExpect(jsonPath("$.cobrado").value(10))
                .andExpect(jsonPath("$.vendedores[0].cliente").value("Kiosco"));
        panel("?fecha=2026-03-11").andExpect(jsonPath("$.vendido").value(0)).andExpect(jsonPath("$.ultimasVentas", hasSize(0)));
        panel("").andExpect(jsonPath("$.vendido").value(0)).andExpect(jsonPath("$.vendedores[0].cliente").value(nullValue()));
    }

    @Test
    void muestraElUltimoClienteVisitadoConLugarYHora() throws Exception {
        var otro = cliente("Almacén", vendedor);
        vender(tBeto, kiosco, 1, 0);
        // Un cobro también es una visita, y trae la ubicación del equipo
        mvc.perform(con(tBeto, post("/api/pagos"), "{\"clienteId\":%d,\"medio\":\"EFECTIVO\",\"importe\":5,\"latitud\":-34.6,\"longitud\":-58.4}".formatted(otro))
                .header("Idempotency-Key", UUID.randomUUID())).andExpect(status().isCreated());
        panel("").andExpect(jsonPath("$.vendedores", hasSize(2))).andExpect(jsonPath("$.vendedores[0].vendedor").value("Beto"))
                .andExpect(jsonPath("$.vendedores[0].cliente").value("Almacén")).andExpect(jsonPath("$.vendedores[0].latitud").value(-34.6))
                .andExpect(jsonPath("$.vendedores[0].direccion").value("Calle 1")).andExpect(jsonPath("$.vendedores[0].visita").isNotEmpty())
                .andExpect(jsonPath("$.vendedores[0].ventas").value(1))
                .andExpect(jsonPath("$.vendedores[1].vendedor").value("Caro")).andExpect(jsonPath("$.vendedores[1].visita").value(nullValue()));
    }

    @Test
    void elCobroDelAdminSumaPeroNoEsUnaVisita() throws Exception {
        pagar(tAdmin, kiosco, 7);
        panel("").andExpect(jsonPath("$.cobrado").value(7)).andExpect(jsonPath("$.vendedores", hasSize(3)))
                .andExpect(jsonPath("$.vendedores[0].vendedor").value("Ana")).andExpect(jsonPath("$.vendedores[0].cobrado").value(7))
                .andExpect(jsonPath("$.vendedores[0].visita").value(nullValue()));
    }

    @Test
    void muestraStockYAlertas() throws Exception {
        vender(tBeto, kiosco, 13, 0);
        panel("").andExpect(jsonPath("$.alertasPendientes").value(1)).andExpect(jsonPath("$.vehiculos", hasSize(2)))
                .andExpect(jsonPath("$.vehiculos[0].vendedor").value("Beto")).andExpect(jsonPath("$.vehiculos[0].items[0].cantidad").value(-3))
                .andExpect(jsonPath("$.vehiculos[1].items[0].cantidad").value(10))
                .andExpect(jsonPath("$.vehiculos[0].descripcion").value("Furgón 02"))
                .andExpect(jsonPath("$.vehiculos[1].descripcion").value(nullValue()))
                .andExpect(jsonPath("$.alertas", hasSize(1))).andExpect(jsonPath("$.alertas[0].stockPrevio").value(10))
                .andExpect(jsonPath("$.alertas[0].cliente").value("Kiosco"))
                .andExpect(jsonPath("$.vendedores[0].vehiculo").value("Furgón 02")).andExpect(jsonPath("$.vendedores[0].alertas").value(1))
                .andExpect(jsonPath("$.vendedores[1].vehiculo").value("CC333CC")).andExpect(jsonPath("$.vendedores[1].alertas").value(0));
        panel("?vendedor=" + caro.getId()).andExpect(jsonPath("$.alertasPendientes").value(0)).andExpect(jsonPath("$.alertas", hasSize(0)));
        jdbc.update("DELETE FROM stock_vehiculo");
        panel("").andExpect(jsonPath("$.vehiculos", hasSize(2))).andExpect(jsonPath("$.vehiculos[0].items", hasSize(0)));
    }

    @Test
    void muestraLasTransferenciasSinResponder() throws Exception {
        var dario = crearUsuario("Darío", "dario-p@test.com", Rol.VENDEDOR);
        mvc.perform(con(tBeto, post("/api/transferencias"), "{\"clienteId\":%d,\"vendedorId\":%d}".formatted(kiosco, caro.getId()))
                .header("Idempotency-Key", UUID.randomUUID())).andExpect(status().isCreated());
        panel("").andExpect(jsonPath("$.transferencias", hasSize(1))).andExpect(jsonPath("$.transferencias[0].cliente").value("Kiosco"))
                .andExpect(jsonPath("$.transferencias[0].a").value("Caro"));
        panel("?vendedor=" + caro.getId()).andExpect(jsonPath("$.transferencias", hasSize(1)));
        panel("?vendedor=" + dario.getId()).andExpect(jsonPath("$.transferencias", hasSize(0)));
        jdbc.update("UPDATE transferencia SET estado = 'RECHAZADA', resuelta_en = now(), resuelta_por = a_id");
        panel("").andExpect(jsonPath("$.transferencias", hasSize(0)));
    }

    @Test
    void esSoloParaElAdmin() throws Exception {
        mvc.perform(con(tBeto, get("/api/panel"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/panel")).andExpect(status().isUnauthorized());
    }

    private Long cliente(String nombre, Usuario de) {
        var c = new Cliente(de);
        c.actualizar(nombre, "5491155551234", "Calle 1", null, null, null);
        return clientes.save(c).getId();
    }

    private void vender(String token, Long cliente, int sodas, int pagado) throws Exception {
        mvc.perform(con(token, post("/api/ventas"), """
                {"clienteId":%d,"items":[{"productoId":%d,"cantidad":%d}],
                 "cobro":{"total":%d,"medio":"EFECTIVO","incluirDeuda":false,"pagado":%d,"confirmarSinStock":true}}"""
                .formatted(cliente, soda, sodas, sodas * 10, pagado)).header("Idempotency-Key", UUID.randomUUID()))
                .andExpect(status().isCreated());
    }

    private void pagar(String token, Long cliente, int importe) throws Exception {
        mvc.perform(con(token, post("/api/pagos"), "{\"clienteId\":%d,\"medio\":\"EFECTIVO\",\"importe\":%d}".formatted(cliente, importe))
                .header("Idempotency-Key", UUID.randomUUID())).andExpect(status().isCreated());
    }

    private ResultActions panel(String filtros) throws Exception {
        return mvc.perform(con(tAdmin, get("/api/panel" + filtros))).andExpect(status().isOk());
    }
}
