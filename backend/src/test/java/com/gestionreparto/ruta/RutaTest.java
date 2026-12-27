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
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Pedidos de Beto para hoy en las cuadras 2, 0 y 1 de una calle, y otro sin ubicación: ids 1 a 4. */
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
    void ofreceLosPendientesHastaEseDia() throws Exception {
        pedido(cliente(vendedor, 5), vendedor, HOY.minusDays(2));
        pedido(cliente(vendedor, 6), vendedor, HOY.plusDays(1));
        pedido(cliente(caro, 7), caro, HOY);
        ver(tBeto, "").andExpect(jsonPath("$.paradas", hasSize(0)))
                .andExpect(jsonPath("$.disponibles[*].pedidoId", contains(5, 1, 2, 3, 4)))
                .andExpect(jsonPath("$.fecha").value(HOY.toString()));
        ver(tBeto, "?fecha=" + HOY.plusDays(1)).andExpect(jsonPath("$.disponibles", hasSize(6)));
    }

    @Test
    void guardaElOrdenElegidoYLoReemplaza() throws Exception {
        guardar(HOY, List.of(3, 1), "").andExpect(status().isOk()).andExpect(jsonPath("$.paradas[*].pedidoId", contains(3, 1)))
                .andExpect(jsonPath("$.disponibles[*].pedidoId", contains(2, 4)));
        guardar(HOY, List.of(1, 2, 3), "").andExpect(status().isOk());
        guardar(HOY, List.of(1, 2, 3), "").andExpect(status().isOk());
        paradas(1, 2, 3);
        // El admin la ve, sin poder tocarla
        ver(tAdmin, "?vendedor=" + vendedor.getId()).andExpect(jsonPath("$.paradas", hasSize(3)));
        guardar(HOY, List.of(), "").andExpect(jsonPath("$.paradas", hasSize(0)));
    }

    @Test
    void ordenaPorCercaniaDesdeLaUbicacion() throws Exception {
        guardar(HOY, List.of(4, 1, 2, 3), ",\"ordenar\":true,\"latitud\":-34.6,\"longitud\":-58.41").andExpect(status().isOk());
        paradas(2, 3, 1, 4); // la que no tiene ubicación queda al final
        guardar(HOY, List.of(4, 1, 2, 3), ",\"ordenar\":true,\"latitud\":-34.6,\"longitud\":-58.30").andExpect(status().isOk());
        paradas(1, 3, 2, 4);
        guardar(HOY, List.of(1, 2, 3), ",\"ordenar\":true").andExpect(status().isOk())
                .andExpect(jsonPath("$.paradas[1].pedidoId").value(3));
    }

    @Test
    void loEntregadoQuedaPrimeroYNoSeReordena() throws Exception {
        guardar(HOY, List.of(1, 2, 3), "").andExpect(status().isOk());
        entregar(2);
        paradas(2, 1, 3);
        // Una pantalla sin actualizar todavía manda el 2
        guardar(HOY, List.of(3, 2, 1), "").andExpect(status().isOk());
        paradas(2, 3, 1);
        ver(tBeto, "").andExpect(jsonPath("$.paradas[0].estado").value("ENTREGADO")).andExpect(jsonPath("$.paradas[0].ventaId").value(1));
        // Si se anula la venta, vuelve a estar pendiente
        mvc.perform(con(tAdmin, post("/api/ventas/1/anular"), "{\"motivo\":\"Error\"}")).andExpect(status().isOk());
        ver(tBeto, "").andExpect(jsonPath("$.paradas[0].estado").value("PENDIENTE"));
    }

    @Test
    void loCanceladoYLoTransferidoSaleDeLaRuta() throws Exception {
        guardar(HOY, List.of(1, 2, 3), "").andExpect(status().isOk());
        mvc.perform(con(tBeto, post("/api/pedidos/1/cancelar"))).andExpect(status().isOk());
        jdbc.update("UPDATE cliente SET vendedor_id = ? WHERE id = (SELECT cliente_id FROM pedido WHERE id = 2)", caro.getId());
        paradas(3);
        ver(tCaro, "").andExpect(jsonPath("$.disponibles[*].pedidoId", contains(2)));
        guardar(HOY, List.of(3, 2), "").andExpect(status().isConflict());
        paradas(3);
    }

    @Test
    void validaYSeparaPorVendedor() throws Exception {
        guardar(HOY.minusDays(1), List.of(1), "").andExpect(status().isBadRequest());
        guardar(HOY, List.of(1, 1), "").andExpect(status().isBadRequest());
        guardar(HOY, List.of(99), "").andExpect(status().isConflict());
        guardar(HOY, List.of(1), "").andExpect(status().isOk());
        // Caro no puede llevarse pedidos ajenos ni ver la ruta de Beto
        mvc.perform(con(tCaro, put("/api/rutas"), cuerpo(HOY, List.of(1), ""))).andExpect(status().isConflict());
        ver(tCaro, "?vendedor=" + vendedor.getId()).andExpect(jsonPath("$.paradas", hasSize(0))).andExpect(jsonPath("$.disponibles", hasSize(0)));
        mvc.perform(con(tAdmin, put("/api/rutas"), cuerpo(HOY, List.of(1), ""))).andExpect(status().isForbidden());
        mvc.perform(con(tAdmin, get("/api/rutas"))).andExpect(status().isBadRequest());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM ruta_parada", Integer.class)).isEqualTo(1);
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
                        "{\"total\":10,\"incluirDeuda\":false,\"pagado\":10,\"confirmarSinStock\":false}")
                .header("Idempotency-Key", UUID.randomUUID())).andExpect(status().isCreated());
    }

    private static String cuerpo(LocalDate fecha, List<Integer> ids, String extra) {
        return "{\"fecha\":\"%s\",\"pedidoIds\":%s%s}".formatted(fecha, ids, extra.isEmpty() ? ",\"ordenar\":false" : extra);
    }

    private ResultActions guardar(LocalDate fecha, List<Integer> ids, String extra) throws Exception {
        return mvc.perform(con(tBeto, put("/api/rutas"), cuerpo(fecha, ids, extra)));
    }

    private ResultActions ver(String token, String filtros) throws Exception {
        return mvc.perform(con(token, get("/api/rutas" + filtros))).andExpect(status().isOk());
    }

    private void paradas(Integer... ids) throws Exception {
        ver(tBeto, "").andExpect(jsonPath("$.paradas[*].pedidoId", contains(ids)));
    }
}
