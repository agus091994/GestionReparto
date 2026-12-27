package com.gestionreparto.alerta;

import com.gestionreparto.PruebaIntegracion;
import com.gestionreparto.cliente.Cliente;
import com.gestionreparto.cliente.ClienteRepository;
import com.gestionreparto.producto.Producto;
import com.gestionreparto.producto.ProductoRepository;
import com.gestionreparto.vehiculo.Vehiculo;
import com.gestionreparto.vehiculo.VehiculoRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** El vehículo de Beto tiene 10 sodas y 10 aguas, a 1 peso cada una. */
class AlertaTest extends PruebaIntegracion {

    @Autowired ClienteRepository clientes;
    @Autowired ProductoRepository productos;
    @Autowired VehiculoRepository vehiculos;

    private String tAdmin;
    private String tVendedor;
    private Long soda;
    private Long agua;
    private Long camion;
    private Long cliente;

    @BeforeEach
    void preparar() throws Exception {
        tAdmin = token(admin);
        tVendedor = token(vendedor);
        camion = vehiculos.save(new Vehiculo("AB123CD", null, vendedor)).getId();
        soda = productos.save(new Producto("Soda", null, BigDecimal.ONE)).getId();
        agua = productos.save(new Producto("Agua", null, BigDecimal.ONE)).getId();
        jdbc.update("INSERT INTO stock_vehiculo VALUES (?, ?, 10), (?, ?, 10)", camion, soda, camion, agua);
        var c = new Cliente(vendedor);
        c.actualizar("Kiosco", "5491155551234", "Calle 1", null, null, null);
        cliente = clientes.save(c).getId();
    }

    @Test
    void laVentaFueraDeStockGeneraUnaAlertaPorProductoFaltante() throws Exception {
        vender(13, 2);
        listar("PENDIENTE").andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].vendedor").value("Beto")).andExpect(jsonPath("$.items[0].vehiculo").value("AB123CD"))
                .andExpect(jsonPath("$.items[0].cliente").value("Kiosco")).andExpect(jsonPath("$.items[0].producto").value("Soda"))
                .andExpect(jsonPath("$.items[0].stockPrevio").value(10)).andExpect(jsonPath("$.items[0].cantidad").value(13))
                .andExpect(jsonPath("$.items[0].diferencia").value(-3)).andExpect(jsonPath("$.items[0].stockActual").value(-3))
                .andExpect(jsonPath("$.items[0].motivo").value("Estaban atrás")).andExpect(jsonPath("$.items[0].fecha").isNotEmpty())
                .andExpect(jsonPath("$.items[0].causa").value(nullValue()));
        pendientes(1);
    }

    @Test
    void venderConStockNoGeneraAlertas() throws Exception {
        vender(10, 10);
        pendientes(0);
    }

    @Test
    void resolverConAjusteCorrigeElStockYQuedaVinculado() throws Exception {
        vender(13, 1);
        var clave = UUID.randomUUID();
        for (int i = 0; i < 2; i++) { // el reintento no ajusta de nuevo
            resolver(1, "{\"causa\":\"CARGA_MAL_REGISTRADA\",\"nota\":\"Faltó anotar\",\"ajuste\":5}", clave)
                    .andExpect(status().isOk()).andExpect(jsonPath("$.causa").value("CARGA_MAL_REGISTRADA"))
                    .andExpect(jsonPath("$.resueltaPor").value("Ana")).andExpect(jsonPath("$.resueltaEn").isNotEmpty())
                    .andExpect(jsonPath("$.ajuste").value(5)).andExpect(jsonPath("$.stockActual").value(2));
        }
        pendientes(0);
        listar("RESUELTA").andExpect(jsonPath("$.items", hasSize(1)));
        mvc.perform(con(tAdmin, get("/api/vehiculos/" + camion + "/movimientos?producto=" + soda)))
                .andExpect(jsonPath("$.items", hasSize(2))).andExpect(jsonPath("$.items[0].tipo").value("AJUSTE"))
                .andExpect(jsonPath("$.items[0].motivo").value("Alerta 1: carga mal registrada. Faltó anotar"))
                .andExpect(jsonPath("$.items[1].ventaId").value(1));
    }

    @Test
    void resolverSinAjusteNoTocaElStockYNoSeRepite() throws Exception {
        vender(13, 1);
        resolver(1, "{\"causa\":\"OTRA\"}", UUID.randomUUID()).andExpect(status().isOk())
                .andExpect(jsonPath("$.ajuste").value(nullValue())).andExpect(jsonPath("$.stockActual").value(-3));
        resolver(1, "{\"causa\":\"OTRA\",\"ajuste\":3}", UUID.randomUUID()).andExpect(status().isConflict());
        assertThat(stock(soda)).isEqualTo(-3);
    }

    @Test
    void validaAlResolver() throws Exception {
        vender(13, 1);
        resolver(1, "{}", UUID.randomUUID()).andExpect(status().isBadRequest());
        resolver(1, "{\"causa\":\"INVENTADA\"}", UUID.randomUUID()).andExpect(status().isBadRequest());
        resolver(1, "{\"causa\":\"OTRA\",\"ajuste\":0}", UUID.randomUUID()).andExpect(status().isBadRequest());
        resolver(99, "{\"causa\":\"OTRA\"}", UUID.randomUUID()).andExpect(status().isNotFound());
        pendientes(1);
    }

    @Test
    void dosResolucionesALaVezAjustanUnaSolaVez() throws Exception {
        vender(13, 1);
        try (var hilos = Executors.newFixedThreadPool(4)) {
            var tareas = new ArrayList<Callable<Integer>>();
            for (int i = 0; i < 4; i++) {
                tareas.add(() -> resolver(1, "{\"causa\":\"OTRA\",\"ajuste\":3}", UUID.randomUUID())
                        .andReturn().getResponse().getStatus());
            }
            var estados = new ArrayList<Integer>();
            for (var r : hilos.invokeAll(tareas)) {
                estados.add(r.get());
            }
            assertThat(estados).containsExactlyInAnyOrder(200, 409, 409, 409);
        }
        assertThat(stock(soda)).isZero();
    }

    @Test
    void soloElAdminVeYResuelveAlertas() throws Exception {
        vender(13, 1);
        for (var ruta : new String[]{"", "/1", "/pendientes", "/reporte"}) {
            mvc.perform(con(tVendedor, get("/api/alertas" + ruta))).andExpect(status().isForbidden());
        }
        mvc.perform(con(tVendedor, post("/api/alertas/1/resolver"), "{\"causa\":\"OTRA\",\"ajuste\":3}")
                .header("Idempotency-Key", UUID.randomUUID())).andExpect(status().isForbidden());
        assertThat(stock(soda)).isEqualTo(-3);
        pendientes(1);
    }

    @Test
    void anularLaVentaCierraSusAlertas() throws Exception {
        vender(13, 12);
        pendientes(2);
        resolver(1, "{\"causa\":\"OTRA\"}", UUID.randomUUID()).andExpect(status().isOk());
        mvc.perform(con(tAdmin, post("/api/ventas/1/anular"), "{\"motivo\":\"Error\"}")).andExpect(status().isOk());
        pendientes(0);
        mvc.perform(con(tAdmin, get("/api/alertas/1"))).andExpect(jsonPath("$.causa").value("OTRA"));
        mvc.perform(con(tAdmin, get("/api/alertas/2"))).andExpect(jsonPath("$.causa").value("VENTA_MAL_CARGADA"))
                .andExpect(jsonPath("$.nota").value("Se anuló la venta"));
        reporte("").andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void elReporteNoCuentaDosVecesElMismoFaltante() throws Exception {
        vender(13, 11); // faltan 3 sodas y 1 agua
        vender(2, 0);   // la soda ya estaba en -3: faltan 2 más
        resolver(1, "{\"causa\":\"OTRA\"}", UUID.randomUUID()).andExpect(status().isOk());
        reporte("").andExpect(jsonPath("$", hasSize(2))).andExpect(jsonPath("$[0].producto").value("Soda"))
                .andExpect(jsonPath("$[0].vendedor").value("Beto")).andExpect(jsonPath("$[0].alertas").value(2))
                .andExpect(jsonPath("$[0].pendientes").value(1)).andExpect(jsonPath("$[0].unidades").value(5))
                .andExpect(jsonPath("$[1].unidades").value(1));
        reporte("?vendedor=" + admin.getId()).andExpect(jsonPath("$", hasSize(0)));
        reporte("?hasta=2020-01-01").andExpect(jsonPath("$", hasSize(0)));
    }

    private void vender(int sodas, int aguas) throws Exception {
        var items = "{\"productoId\":%d,\"cantidad\":%d}".formatted(soda, sodas)
                + (aguas == 0 ? "" : ",{\"productoId\":%d,\"cantidad\":%d}".formatted(agua, aguas));
        mvc.perform(con(tVendedor, post("/api/ventas"), """
                {"clienteId":%d,"items":[%s],"cobro":{"total":%d,"medio":"EFECTIVO","incluirDeuda":false,"pagado":0,
                 "confirmarSinStock":true,"motivoSinStock":"Estaban atrás"}}""".formatted(cliente, items, sodas + aguas))
                .header("Idempotency-Key", UUID.randomUUID())).andExpect(status().isCreated());
    }

    private ResultActions resolver(long id, String cuerpo, UUID clave) throws Exception {
        return mvc.perform(con(tAdmin, post("/api/alertas/" + id + "/resolver"), cuerpo).header("Idempotency-Key", clave));
    }

    private ResultActions listar(String estado) throws Exception {
        return mvc.perform(con(tAdmin, get("/api/alertas?estado=" + estado))).andExpect(status().isOk());
    }

    private ResultActions reporte(String filtros) throws Exception {
        return mvc.perform(con(tAdmin, get("/api/alertas/reporte" + filtros))).andExpect(status().isOk());
    }

    private void pendientes(int esperadas) throws Exception {
        mvc.perform(con(tAdmin, get("/api/alertas/pendientes"))).andExpect(jsonPath("$.cantidad").value(esperadas));
    }

    private int stock(Long producto) {
        return jdbc.queryForObject("SELECT cantidad FROM stock_vehiculo WHERE vehiculo_id = ? AND producto_id = ?",
                Integer.class, camion, producto);
    }
}
