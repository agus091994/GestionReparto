package com.gestionreparto.transferencia;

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
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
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

/** Beto tiene al cliente "Kiosco"; Caro y Dani son los otros vendedores. */
class TransferenciaTest extends PruebaIntegracion {

    @Autowired ClienteRepository clientes;
    @Autowired ProductoRepository productos;
    @Autowired VehiculoRepository vehiculos;

    private Usuario caro;
    private String tAdmin;
    private String tBeto;
    private String tCaro;
    private String tDani;
    private Long kiosco;

    @BeforeEach
    void preparar() throws Exception {
        caro = crearUsuario("Caro", "caro-t@test.com", Rol.VENDEDOR);
        var dani = crearUsuario("Dani", "dani-t@test.com", Rol.VENDEDOR);
        tAdmin = token(admin);
        tBeto = token(vendedor);
        tCaro = token(caro);
        tDani = token(dani);
        kiosco = cliente("Kiosco", vendedor);
    }

    @Test
    void elClientePasaConHistorialDeudaYPedidosSinCambiarQuienLosHizo() throws Exception {
        var soda = productos.save(new Producto("Soda", null, BigDecimal.TEN)).getId();
        var camion = vehiculos.save(new Vehiculo("AB123CD", null, vendedor)).getId();
        jdbc.update("INSERT INTO stock_vehiculo VALUES (?, ?, 100)", camion, soda);
        mvc.perform(con(tBeto, post("/api/ventas"), """
                {"clienteId":%d,"items":[{"productoId":%d,"cantidad":3}],"cobro":{"total":30,"medio":"EFECTIVO","incluirDeuda":false,"pagado":10,"confirmarSinStock":false}}"""
                .formatted(kiosco, soda)).header("Idempotency-Key", UUID.randomUUID())).andExpect(status().isCreated());
        mvc.perform(con(tBeto, post("/api/pedidos"), """
                {"clienteId":%d,"fechaEntrega":"%s","items":[{"productoId":%d,"cantidad":1}]}"""
                .formatted(kiosco, LocalDate.now(ZoneId.of("America/Argentina/Buenos_Aires")), soda))
                .header("Idempotency-Key", UUID.randomUUID())).andExpect(status().isCreated());

        directa(caro.getId(), "Cambio de zona", kiosco).andExpect(status().isNoContent());

        ve(tBeto, 404);
        mvc.perform(con(tBeto, get("/api/clientes"))).andExpect(jsonPath("$.items", hasSize(0)));
        mvc.perform(con(tBeto, get("/api/pedidos"))).andExpect(jsonPath("$.items", hasSize(0)));
        mvc.perform(con(tBeto, get("/api/deudores"))).andExpect(jsonPath("$.total").value(0));
        mvc.perform(con(tBeto, post("/api/pagos"), "{\"clienteId\":%d,\"medio\":\"EFECTIVO\",\"importe\":5}".formatted(kiosco))
                .header("Idempotency-Key", UUID.randomUUID())).andExpect(status().isNotFound());

        mvc.perform(con(tCaro, get("/api/clientes/" + kiosco))).andExpect(jsonPath("$.saldo").value(20));
        mvc.perform(con(tCaro, get("/api/clientes/" + kiosco + "/historial"))).andExpect(jsonPath("$.items", hasSize(2)))
                .andExpect(jsonPath("$.items[0].vendedor").value("Beto")).andExpect(jsonPath("$.items[1].vendedor").value("Beto"));
        mvc.perform(con(tCaro, get("/api/pedidos"))).andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].creadoPor").value("Beto"));
        mvc.perform(con(tCaro, get("/api/ventas/1"))).andExpect(status().isOk()).andExpect(jsonPath("$.vendedor").value("Beto"));
        // La venta y el cobro siguen siendo de Beto
        mvc.perform(con(tBeto, get("/api/ventas"))).andExpect(jsonPath("$.items", hasSize(1)));
        mvc.perform(con(tBeto, get("/api/pagos"))).andExpect(jsonPath("$.items", hasSize(1)));

        listar(tAdmin, 1).andExpect(jsonPath("$.items[0].cliente").value("Kiosco")).andExpect(jsonPath("$.items[0].de").value("Beto"))
                .andExpect(jsonPath("$.items[0].a").value("Caro")).andExpect(jsonPath("$.items[0].hechaPor").value("Ana"))
                .andExpect(jsonPath("$.items[0].motivo").value("Cambio de zona")).andExpect(jsonPath("$.items[0].fecha").isNotEmpty())
                .andExpect(jsonPath("$.items[0].estado").value("ACEPTADA"));
    }

    @Test
    void elAdminPasaVariosTodosONinguno() throws Exception {
        var almacen = cliente("Almacén", vendedor);
        var deCaro = cliente("Bar", caro);
        directa(caro.getId(), null, kiosco, almacen, deCaro).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Bar ya es de Caro"));
        directa(caro.getId(), null, kiosco, 999L).andExpect(status().isNotFound());
        directa(admin.getId(), null, kiosco).andExpect(status().isBadRequest());
        assertThat(vendedorDe(kiosco)).isEqualTo(vendedor.getId());
        listar(tAdmin, 0);

        directa(caro.getId(), null, kiosco, almacen).andExpect(status().isNoContent());
        assertThat(vendedorDe(kiosco)).isEqualTo(caro.getId());
        assertThat(vendedorDe(almacen)).isEqualTo(caro.getId());
        listar(tAdmin, 2);
        avisos(tAdmin, 0);
    }

    @Test
    void reintentarLaDirectaNoLaRepite() throws Exception {
        var clave = UUID.randomUUID();
        directa(clave, caro.getId(), null, kiosco).andExpect(status().isNoContent());
        directa(clave, caro.getId(), null, kiosco).andExpect(status().isNoContent());
        listar(tAdmin, 1);
    }

    @Test
    void elVendedorPideYElOtroAcepta() throws Exception {
        jdbc.update("UPDATE cliente SET saldo = 700 WHERE id = ?", kiosco);
        solicitar(tBeto, kiosco, caro.getId()).andExpect(status().isCreated()).andExpect(jsonPath("$.estado").value("PENDIENTE"));
        ve(tBeto, 200);
        ve(tCaro, 404);
        avisos(tCaro, 1);
        avisos(tAdmin, 1);
        // Quien recibe ve la deuda antes de decidir
        listar(tCaro, 1).andExpect(jsonPath("$.items[0].saldo").value(700)).andExpect(jsonPath("$.items[0].pedidosPendientes").value(0));
        mvc.perform(con(tAdmin, post("/api/transferencias/vistas"))).andExpect(status().isNoContent());
        avisos(tAdmin, 0);

        responder(tCaro, "aceptar").andExpect(status().isOk()).andExpect(jsonPath("$.resueltaPor").value("Caro"))
                .andExpect(jsonPath("$.hechaPor").value("Beto"));
        ve(tBeto, 404);
        ve(tCaro, 200);
        avisos(tCaro, 0);
        avisos(tAdmin, 1);
        listar(tBeto, 1).andExpect(jsonPath("$.items[0].saldo").value(nullValue())).andExpect(jsonPath("$.items[0].direccion").value(nullValue()));
        responder(tCaro, "aceptar").andExpect(status().isConflict());
    }

    @Test
    void rechazarOCancelarDejaTodoIgual() throws Exception {
        solicitar(tBeto, kiosco, caro.getId()).andExpect(status().isCreated());
        solicitar(tBeto, kiosco, caro.getId()).andExpect(status().isConflict());
        responder(tCaro, "rechazar").andExpect(jsonPath("$.estado").value("RECHAZADA"));
        solicitar(tBeto, kiosco, caro.getId()).andExpect(status().isCreated());
        mvc.perform(con(tBeto, post("/api/transferencias/2/cancelar"))).andExpect(jsonPath("$.estado").value("CANCELADA"));
        mvc.perform(con(tCaro, post("/api/transferencias/2/aceptar"))).andExpect(status().isConflict());
        assertThat(vendedorDe(kiosco)).isEqualTo(vendedor.getId());
    }

    @Test
    void cadaUnoHaceSoloLoSuyo() throws Exception {
        solicitar(tCaro, kiosco, caro.getId()).andExpect(status().isNotFound()); // cliente ajeno
        solicitar(tBeto, kiosco, vendedor.getId()).andExpect(status().isConflict()); // a sí mismo
        solicitar(tBeto, kiosco, admin.getId()).andExpect(status().isBadRequest());
        solicitar(tAdmin, kiosco, caro.getId()).andExpect(status().isForbidden());
        solicitar(tBeto, kiosco, caro.getId()).andExpect(status().isCreated());

        responder(tBeto, "aceptar").andExpect(status().isNotFound()); // no puede aceptarla quien la pidió
        responder(tDani, "aceptar").andExpect(status().isNotFound());
        responder(tDani, "cancelar").andExpect(status().isNotFound());
        responder(tCaro, "cancelar").andExpect(status().isNotFound());
        responder(tAdmin, "aceptar").andExpect(status().isForbidden());
        listar(tDani, 0);
        mvc.perform(con(tBeto, post("/api/transferencias/vistas"))).andExpect(status().isForbidden());
        mvc.perform(con(tBeto, post("/api/transferencias/directa"), "{\"clienteIds\":[%d],\"vendedorId\":%d}".formatted(kiosco, caro.getId()))
                .header("Idempotency-Key", UUID.randomUUID())).andExpect(status().isForbidden());
        assertThat(vendedorDe(kiosco)).isEqualTo(vendedor.getId());
        responder(tAdmin, "cancelar").andExpect(status().isOk());
    }

    @Test
    void laDirectaCancelaElPedidoPendiente() throws Exception {
        solicitar(tBeto, kiosco, caro.getId()).andExpect(status().isCreated());
        var dani = usuarios.findByEmail("dani-t@test.com").orElseThrow().getId();
        directa(dani, null, kiosco).andExpect(status().isNoContent());
        responder(tCaro, "aceptar").andExpect(status().isConflict());
        assertThat(vendedorDe(kiosco)).isEqualTo(dani);
        avisos(tCaro, 0);
    }

    @Test
    void noSeDaDeBajaConUnPasePendiente() throws Exception {
        solicitar(tBeto, kiosco, caro.getId()).andExpect(status().isCreated());
        mvc.perform(con(tBeto, delete("/api/clientes/" + kiosco))).andExpect(status().isConflict());
        responder(tBeto, "cancelar").andExpect(status().isOk());
        mvc.perform(con(tBeto, delete("/api/clientes/" + kiosco))).andExpect(status().isNoContent());
        directa(caro.getId(), null, kiosco).andExpect(status().isConflict());
    }

    /** Aceptar, cancelar y transferir a la vez: gana una sola y el dueño coincide con el historial. */
    @Test
    void operacionesALaVezNoSePisan() throws Exception {
        var dani = usuarios.findByEmail("dani-t@test.com").orElseThrow().getId();
        try (var hilos = Executors.newFixedThreadPool(3)) {
            for (int i = 0; i < 5; i++) {
                var c = cliente("Cliente " + i, vendedor);
                var id = json.readTree(solicitar(tBeto, c, caro.getId()).andReturn().getResponse().getContentAsString()).get("id").asLong();
                var estados = hilos.invokeAll(List.<Callable<Integer>>of(
                        () -> mvc.perform(con(tCaro, post("/api/transferencias/" + id + "/aceptar"))).andReturn().getResponse().getStatus(),
                        () -> mvc.perform(con(tBeto, post("/api/transferencias/" + id + "/cancelar"))).andReturn().getResponse().getStatus(),
                        () -> directa(dani, null, c).andReturn().getResponse().getStatus()));
                for (var e : estados) {
                    assertThat(e.get()).isIn(200, 204, 409);
                }
                // La directa siempre se puede hacer, antes o después de aceptar
                assertThat(vendedorDe(c)).isEqualTo(dani);
                assertThat(jdbc.queryForObject("SELECT count(*) FROM transferencia WHERE cliente_id = ? AND estado = 'PENDIENTE'",
                        Integer.class, c)).isZero();
            }
        }
    }

    private Long cliente(String nombre, Usuario de) {
        var c = new Cliente(de);
        c.actualizar(nombre, "5491155551234", "Calle 1", null, null, null);
        return clientes.save(c).getId();
    }

    private Long vendedorDe(Long cliente) {
        return jdbc.queryForObject("SELECT vendedor_id FROM cliente WHERE id = ?", Long.class, cliente);
    }

    private ResultActions directa(Long destino, String motivo, Long... ids) throws Exception {
        return directa(UUID.randomUUID(), destino, motivo, ids);
    }

    private ResultActions directa(UUID clave, Long destino, String motivo, Long... ids) throws Exception {
        return mvc.perform(con(tAdmin, post("/api/transferencias/directa"), "{\"clienteIds\":%s,\"vendedorId\":%d,\"motivo\":%s}"
                .formatted(List.of(ids), destino, motivo == null ? null : "\"" + motivo + "\"")).header("Idempotency-Key", clave));
    }

    private ResultActions solicitar(String token, Long cliente, Long destino) throws Exception {
        return mvc.perform(con(token, post("/api/transferencias"), "{\"clienteId\":%d,\"vendedorId\":%d}".formatted(cliente, destino))
                .header("Idempotency-Key", UUID.randomUUID()));
    }

    private ResultActions responder(String token, String accion) throws Exception {
        return mvc.perform(con(token, post("/api/transferencias/1/" + accion)));
    }

    private void ve(String token, int estado) throws Exception {
        mvc.perform(con(token, get("/api/clientes/" + kiosco))).andExpect(status().is(estado));
    }

    private ResultActions listar(String token, int esperadas) throws Exception {
        return mvc.perform(con(token, get("/api/transferencias"))).andExpect(jsonPath("$.items", hasSize(esperadas)));
    }

    private void avisos(String token, int esperados) throws Exception {
        mvc.perform(con(token, get("/api/transferencias/avisos"))).andExpect(jsonPath("$.cantidad").value(esperados));
    }
}
