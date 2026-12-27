package com.gestionreparto.ruta;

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
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Clientes de Beto con un pedido cada uno para hoy, en las cuadras 2, 0 y 1 de una calle, y otro sin ubicación: ids 1 a 4. */
class RutaTest extends PruebaIntegracion {

    private static final LocalDate HOY = LocalDate.now(ZoneId.of("America/Argentina/Buenos_Aires"));

    @Autowired ClienteRepository clientes;
    @Autowired ProductoRepository productos;
    @Autowired VehiculoRepository vehiculos;

    private Usuario caro;
    private String tBeto;
    private String tCaro;
    private String tAdmin;
    private Long soda;

    @BeforeEach
    void preparar() throws Exception {
        caro = crearUsuario("Caro", "caro-r@test.com", Rol.VENDEDOR);
        tBeto = token(vendedor);
        tCaro = token(caro);
        tAdmin = token(admin);
        soda = productos.save(new Producto("Soda", null, BigDecimal.TEN)).getId();
        var camion = vehiculos.save(new Vehiculo("AB123CD", null, vendedor)).getId();
        jdbc.update("INSERT INTO stock_vehiculo VALUES (?, ?, 100)", camion, soda);
        for (var cuadra : new Integer[]{2, 0, 1, null}) {
            pedido(cliente(vendedor, cuadra), vendedor, HOY);
        }
    }

    @Test
    void ofreceLosClientesConPedidosHastaEseDia() throws Exception {
        pedido(cliente(vendedor, 5), vendedor, HOY.minusDays(2));
        pedido(cliente(vendedor, 6), vendedor, HOY.plusDays(1));
        pedido(cliente(caro, 7), caro, HOY);
        pedido(1L, vendedor, HOY);
        ver(tBeto, "").andExpect(jsonPath("$.paradas", hasSize(0)))
                .andExpect(jsonPath("$.disponibles[*].clienteId", contains(1, 2, 3, 4, 5)))
                .andExpect(jsonPath("$.disponibles[0].pedidos[*].id", contains(1, 8)))
                .andExpect(jsonPath("$.fecha").value(HOY.toString()));
        ver(tBeto, "?fecha=" + HOY.plusDays(1)).andExpect(jsonPath("$.disponibles", hasSize(6)));
    }

    @Test
    void cadaDiaTraeSoloALosQueLesToca() throws Exception {
        dias(tBeto, 1, HOY, HOY.plusDays(2)).andExpect(status().isOk());
        dias(tAdmin, 2, HOY.plusDays(1)).andExpect(status().isOk());
        paradas(1);
        dia(HOY.plusDays(1), 2);
        dia(HOY.plusDays(2), 1);
        dia(HOY.plusDays(7), 1);
        // Suma uno de otro día solo por hoy, y saca de hoy al que le tocaba
        marcar(HOY, "PENDIENTE", 2).andExpect(status().isOk());
        marcar(HOY, "QUITADA", 1).andExpect(jsonPath("$.paradas[*].clienteId", contains(2)))
                .andExpect(jsonPath("$.paradas[0].programada").value(false));
        dia(HOY.plusDays(7), 1);
        // Al cambiar los días, los próximos se acomodan solos
        dias(tBeto, 1).andExpect(jsonPath("$.dias", hasSize(0)));
        dia(HOY.plusDays(2));
    }

    @Test
    void avisaLosQueFaltaronYDejaPasarlosODescartarlos() throws Exception {
        var ayer = HOY.minusDays(1);
        for (int c : new int[]{1, 2, 3, 4}) {
            tocabaDesde(c, ayer, HOY.minusDays(20));
        }
        // El 3 compró ayer y el 4 pagó ayer
        jdbc.update("INSERT INTO visita VALUES (4, ?, 'VISITADA', FALSE)", ayer);
        jdbc.update("""
                INSERT INTO venta (cliente_id, vendedor_id, vehiculo_id, fecha, total, saldo_anterior, incluye_deuda, total_a_cobrar, pagado, saldo_posterior)
                VALUES (3, ?, 1, now() - interval '1 day', 10, 0, FALSE, 10, 10, 0)""", vendedor.getId());
        ver(tBeto, "").andExpect(jsonPath("$.atrasadas[*].clienteId", contains(1, 2)))
                .andExpect(jsonPath("$.atrasadas[0].fecha").value(ayer.toString()));
        ver(tCaro, "").andExpect(jsonPath("$.atrasadas", hasSize(0)));

        // Mañana: sale de lo atrasado, aunque también había faltado la semana anterior
        pasar(1, ayer, HOY.plusDays(1)).andExpect(status().isOk()).andExpect(jsonPath("$.atrasadas[*].clienteId", contains(2)));
        pasar(1, ayer, HOY.plusDays(1)).andExpect(status().isOk());
        dia(HOY.plusDays(1), 1);
        pasar(2, ayer, null).andExpect(jsonPath("$.atrasadas", hasSize(0))).andExpect(jsonPath("$.paradas", hasSize(0)));
        // Sigue teniendo su día fijo
        dia(HOY.plusDays(6), 1, 2, 3, 4);
    }

    @Test
    void loAgregadoQueNoSeVisitoTambienQuedaPendiente() throws Exception {
        jdbc.update("INSERT INTO visita VALUES (1, ?, 'PENDIENTE', TRUE, 1)", HOY.minusDays(3));
        jdbc.update("INSERT INTO visita VALUES (2, ?, 'PENDIENTE', FALSE, 2)", HOY.minusDays(3)); // solo guardaba el orden
        ver(tBeto, "").andExpect(jsonPath("$.atrasadas[*].clienteId", contains(1)));
        // Si hoy se lo suma a la ruta, ya no hace falta reclamarlo
        marcar(HOY, "PENDIENTE", 1).andExpect(jsonPath("$.atrasadas", hasSize(0)));
        marcar(HOY, "VISITADA", 1).andExpect(jsonPath("$.paradas[0].visitado").value(true)).andExpect(jsonPath("$.paradas[0].marcada").value(true));
        marcar(HOY, "PENDIENTE", 1).andExpect(jsonPath("$.paradas[0].visitado").value(false));
        // El de hoy también se puede dejar para otro día
        pasar(1, HOY, HOY.plusDays(4)).andExpect(jsonPath("$.paradas", hasSize(0)));
        dia(HOY.plusDays(4), 1);
    }

    @Test
    void unDiaNuevoNoInventaFaltas() throws Exception {
        dias(tBeto, 1, HOY.minusDays(1)).andExpect(status().isOk());
        ver(tBeto, "").andExpect(jsonPath("$.atrasadas", hasSize(0)));
        // Volver a guardar no reinicia la cuenta
        jdbc.update("UPDATE dia_visita SET desde = ?", HOY.minusDays(8));
        dias(tBeto, 1, HOY.minusDays(1), HOY.plusDays(1)).andExpect(jsonPath("$.dias", hasSize(2)));
        ver(tBeto, "").andExpect(jsonPath("$.atrasadas", hasSize(1)));
    }

    @Test
    void elClienteNuevoPuedeVenirConSusDias() throws Exception {
        var manana = HOY.plusDays(1);
        crearCliente(tBeto, ",\"dias\":[%d]".formatted(manana.getDayOfWeek().getValue())).andExpect(status().isCreated());
        crearCliente(tAdmin, ",\"vendedorId\":%d,\"dias\":[%d]".formatted(vendedor.getId(), manana.getDayOfWeek().getValue()))
                .andExpect(status().isCreated());
        // Los días son opcionales
        crearCliente(tBeto, "").andExpect(status().isCreated());
        crearCliente(tBeto, ",\"dias\":[]").andExpect(status().isCreated());
        dia(manana, 5, 6);
        paradas();
        ver(tBeto, "").andExpect(jsonPath("$.atrasadas", hasSize(0)));
        crearCliente(tBeto, ",\"dias\":[8]").andExpect(status().isBadRequest());
    }

    @Test
    void guardaElOrdenElegidoSinPerderClientes() throws Exception {
        marcar(HOY, "PENDIENTE", 1, 2, 3).andExpect(status().isOk());
        ordenar(List.of(3, 1, 2), "").andExpect(status().isOk());
        paradas(3, 1, 2);
        // Una pantalla vieja no conoce al 2 y todavía manda uno que no está
        ordenar(List.of(1, 3, 99), "").andExpect(status().isOk());
        paradas(1, 3, 2);
        ver(tAdmin, "?vendedor=" + vendedor.getId()).andExpect(jsonPath("$.paradas", hasSize(3)));
    }

    @Test
    void ordenaPorCercaniaDesdeLaUbicacion() throws Exception {
        marcar(HOY, "PENDIENTE", 1, 2, 3, 4).andExpect(status().isOk());
        ordenar(List.of(4, 1, 2, 3), ",\"ordenar\":true,\"latitud\":-34.6,\"longitud\":-58.41").andExpect(status().isOk());
        paradas(2, 3, 1, 4); // la que no tiene ubicación queda al final
        ordenar(List.of(4, 1, 2, 3), ",\"ordenar\":true,\"latitud\":-34.6,\"longitud\":-58.30").andExpect(status().isOk());
        paradas(1, 3, 2, 4);
    }

    @Test
    void loVisitadoQuedaPrimeroYNoSeReordena() throws Exception {
        marcar(HOY, "PENDIENTE", 1, 2, 3).andExpect(status().isOk());
        entregar(2);
        paradas(2, 1, 3);
        ordenar(List.of(3, 2, 1), "").andExpect(status().isOk());
        paradas(2, 3, 1);
        ver(tBeto, "").andExpect(jsonPath("$.paradas[0].visitado").value(true)).andExpect(jsonPath("$.paradas[0].ventaId").value(1))
                .andExpect(jsonPath("$.paradas[0].pedidos", hasSize(0)));
        // Si se anula la venta, vuelve a estar pendiente
        mvc.perform(con(tAdmin, post("/api/ventas/1/anular"), "{\"motivo\":\"Error\"}")).andExpect(status().isOk());
        ver(tBeto, "").andExpect(jsonPath("$.paradas[0].visitado").value(false));
    }

    @Test
    void unCobroDelVendedorEsUnaVisitaYElDelAdminNo() throws Exception {
        marcar(HOY, "PENDIENTE", 1).andExpect(status().isOk());
        pagar(tAdmin);
        ver(tBeto, "").andExpect(jsonPath("$.paradas[0].visitado").value(false));
        pagar(tBeto);
        ver(tBeto, "").andExpect(jsonPath("$.paradas[0].visitado").value(true)).andExpect(jsonPath("$.paradas[0].marcada").value(false));
    }

    @Test
    void elClienteTransferidoSigueConSusDiasEnLaOtraRuta() throws Exception {
        dias(tBeto, 1, HOY).andExpect(status().isOk());
        dias(tBeto, 2, HOY).andExpect(status().isOk());
        jdbc.update("UPDATE cliente SET vendedor_id = ? WHERE id = 2", caro.getId());
        paradas(1);
        ver(tCaro, "").andExpect(jsonPath("$.paradas[*].clienteId", contains(2)));
    }

    @Test
    void alReactivarloNoReclamaLoQuePasoMientrasEstuvoDeBaja() throws Exception {
        tocabaDesde(4, HOY.minusDays(1), HOY.minusDays(20));
        jdbc.update("UPDATE cliente SET activo = FALSE WHERE id = 4");
        ver(tBeto, "").andExpect(jsonPath("$.atrasadas", hasSize(0)));
        mvc.perform(con(tAdmin, post("/api/clientes/4/reactivar"))).andExpect(status().isOk());
        ver(tBeto, "").andExpect(jsonPath("$.atrasadas", hasSize(0)));
        dia(HOY.plusDays(6), 4);
    }

    @Test
    void validaYSeparaPorVendedor() throws Exception {
        marcar(HOY.minusDays(1), "PENDIENTE", 1).andExpect(status().isBadRequest());
        marcar(HOY.plusDays(1), "VISITADA", 1).andExpect(status().isBadRequest());
        marcar(HOY, "PENDIENTE", 99).andExpect(status().isConflict());
        pasar(1, HOY.minusDays(1), HOY.minusDays(1)).andExpect(status().isBadRequest());
        pasar(1, HOY, HOY).andExpect(status().isBadRequest());
        var hoy = "{\"fecha\":\"%s\",\"clienteIds\":[1],\"estado\":\"PENDIENTE\"}".formatted(HOY);
        // Caro no puede llevarse clientes ajenos, cambiarles los días ni ver la ruta de Beto
        mvc.perform(con(tCaro, put("/api/rutas/visitas"), hoy)).andExpect(status().isConflict());
        mvc.perform(con(tCaro, put("/api/rutas/pasar"), "{\"clienteId\":1,\"desde\":\"%s\"}".formatted(HOY))).andExpect(status().isConflict());
        dias(tCaro, 1, HOY).andExpect(status().isNotFound());
        dias(tBeto, 1, HOY).andExpect(status().isOk());
        ver(tCaro, "?vendedor=" + vendedor.getId()).andExpect(jsonPath("$.paradas", hasSize(0))).andExpect(jsonPath("$.disponibles", hasSize(0)));
        mvc.perform(con(tCaro, get("/api/rutas/dias?vendedor=" + vendedor.getId()))).andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(con(tAdmin, get("/api/rutas/dias?vendedor=" + vendedor.getId()))).andExpect(jsonPath("$", hasSize(4)))
                .andExpect(jsonPath("$[0].dias", contains(HOY.getDayOfWeek().getValue())));
        mvc.perform(con(tAdmin, get("/api/rutas/dias"))).andExpect(status().isBadRequest());
        mvc.perform(con(tAdmin, put("/api/rutas/visitas"), hoy)).andExpect(status().isForbidden());
        mvc.perform(con(tAdmin, get("/api/rutas"))).andExpect(status().isBadRequest());
        mvc.perform(con(tBeto, put("/api/rutas/dias/1"), "{\"dias\":[8]}")).andExpect(status().isBadRequest());
    }

    private ResultActions crearCliente(String token, String extra) throws Exception {
        return mvc.perform(con(token, post("/api/clientes"),
                "{\"nombre\":\"Nuevo\",\"telefono\":\"5491155551234\",\"direccion\":\"Calle 1\"%s}".formatted(extra)));
    }

    private Long cliente(Usuario de, Integer cuadra) {
        var c = new Cliente(de);
        c.actualizar("Cliente", "5491155551234", "Calle 1", cuadra == null ? null : new BigDecimal("-34.6"),
                cuadra == null ? null : new BigDecimal("-58.4").add(new BigDecimal("0.001").multiply(BigDecimal.valueOf(cuadra))), null);
        return clientes.save(c).getId();
    }

    private void pedido(Long cliente, Usuario de, LocalDate fecha) {
        var id = jdbc.queryForObject("INSERT INTO pedido (cliente_id, fecha_entrega, total, creado_por) VALUES (?, ?, 10, ?) RETURNING id",
                Long.class, cliente, fecha, de.getId());
        jdbc.update("INSERT INTO pedido_item VALUES (?, ?, 'Soda', 1, 10)", id, soda);
    }

    private void entregar(long pedido) throws Exception {
        mvc.perform(con(tBeto, post("/api/pedidos/" + pedido + "/entregar"),
                        "{\"total\":10,\"medio\":\"EFECTIVO\",\"incluirDeuda\":false,\"pagado\":10,\"confirmarSinStock\":false}")
                .header("Idempotency-Key", UUID.randomUUID())).andExpect(status().isCreated());
    }

    private void pagar(String token) throws Exception {
        mvc.perform(con(token, post("/api/pagos"), "{\"clienteId\":1,\"medio\":\"EFECTIVO\",\"importe\":5}").header("Idempotency-Key", UUID.randomUUID()))
                .andExpect(status().isCreated());
    }

    private void tocabaDesde(int cliente, LocalDate dia, LocalDate desde) {
        jdbc.update("INSERT INTO dia_visita VALUES (?, ?, ?)", cliente, dia.getDayOfWeek().getValue(), desde);
    }

    private ResultActions dias(String token, int cliente, LocalDate... dias) throws Exception {
        var numeros = Arrays.stream(dias).map(d -> d.getDayOfWeek().getValue()).toList();
        return mvc.perform(con(token, put("/api/rutas/dias/" + cliente), "{\"dias\":%s}".formatted(numeros)));
    }

    private ResultActions marcar(LocalDate fecha, String estado, Integer... clientes) throws Exception {
        return mvc.perform(con(tBeto, put("/api/rutas/visitas"),
                "{\"fecha\":\"%s\",\"clienteIds\":%s,\"estado\":\"%s\"}".formatted(fecha, List.of(clientes), estado)));
    }

    private ResultActions pasar(int cliente, LocalDate desde, LocalDate hasta) throws Exception {
        return mvc.perform(con(tBeto, put("/api/rutas/pasar"), "{\"clienteId\":%d,\"desde\":\"%s\",\"hasta\":%s}"
                .formatted(cliente, desde, hasta == null ? null : "\"" + hasta + "\"")));
    }

    private ResultActions ordenar(List<Integer> ids, String extra) throws Exception {
        return mvc.perform(con(tBeto, put("/api/rutas/orden"), "{\"fecha\":\"%s\",\"clienteIds\":%s%s}"
                .formatted(HOY, ids, extra.isEmpty() ? ",\"ordenar\":false" : extra)));
    }

    private void dia(LocalDate fecha, Integer... clientes) throws Exception {
        var ruta = ver(tBeto, "?fecha=" + fecha).andExpect(jsonPath("$.paradas", hasSize(clientes.length)));
        if (clientes.length > 0) {
            ruta.andExpect(jsonPath("$.paradas[*].clienteId", contains(clientes)));
        }
    }

    private ResultActions ver(String token, String filtros) throws Exception {
        return mvc.perform(con(token, get("/api/rutas" + filtros))).andExpect(status().isOk());
    }

    private void paradas(Integer... ids) throws Exception {
        dia(HOY, ids);
    }
}
