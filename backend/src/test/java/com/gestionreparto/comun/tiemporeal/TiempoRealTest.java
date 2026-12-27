package com.gestionreparto.comun.tiemporeal;

import com.gestionreparto.PruebaIntegracion;
import com.gestionreparto.cliente.Cliente;
import com.gestionreparto.cliente.ClienteRepository;
import com.gestionreparto.producto.Producto;
import com.gestionreparto.producto.ProductoRepository;
import com.gestionreparto.usuario.Rol;
import com.gestionreparto.vehiculo.Vehiculo;
import com.gestionreparto.vehiculo.VehiculoRepository;
import java.lang.reflect.Type;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.messaging.simp.stomp.*;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class TiempoRealTest extends PruebaIntegracion {

    @Value("${local.server.port}") int puerto;
    @Autowired VehiculoRepository vehiculos;
    @Autowired ProductoRepository productos;
    @Autowired ClienteRepository clientes;

    /** Registra mensajes recibidos y el corte de la conexión. */
    private static class Oyente extends StompSessionHandlerAdapter {
        final LinkedBlockingQueue<String> mensajes = new LinkedBlockingQueue<>();
        final CompletableFuture<Void> cortada = new CompletableFuture<>();

        @Override
        public Type getPayloadType(StompHeaders headers) {
            return byte[].class;
        }

        @Override
        public void handleFrame(StompHeaders headers, Object payload) {
            if (headers.getSubscription() != null) {
                mensajes.add(new String((byte[]) payload, StandardCharsets.UTF_8));
            }
        }

        @Override
        public void handleException(StompSession session, StompCommand command, StompHeaders headers, byte[] payload,
                                    Throwable e) {
            throw new IllegalStateException(e);
        }

        @Override
        public void handleTransportError(StompSession session, Throwable e) {
            cortada.complete(null);
        }
    }

    @Test
    void elAdminRecibeElCambioDeStock() throws Exception {
        var camion = vehiculos.save(new Vehiculo("AB123CD", null, vendedor));
        var soda = productos.save(new Producto("Soda", null, BigDecimal.TEN));
        var oyente = new Oyente();
        var t = token(admin);
        conectar(t, oyente).subscribe("/topic/admin/stock", oyente);
        String mensaje = null;
        // La suscripción se registra en segundo plano: se reintenta hasta recibir el aviso
        for (int i = 0; i < 10 && mensaje == null; i++) {
            mvc.perform(con(t, post("/api/vehiculos/" + camion.getId() + "/movimientos"),
                            "{\"tipo\":\"CARGA\",\"items\":[{\"productoId\":%d,\"cantidad\":1}]}".formatted(soda.getId()))
                            .header("Idempotency-Key", UUID.randomUUID())).andExpect(status().isOk());
            mensaje = oyente.mensajes.poll(1, TimeUnit.SECONDS);
        }
        assertThat(mensaje).isEqualTo("{\"vehiculoId\":" + camion.getId() + "}");
    }

    @Test
    void elAdminSeEnteraDeCadaCobro() throws Exception {
        var cliente = new Cliente(vendedor);
        cliente.actualizar("Kiosco", "5491155551234", "Calle 1", null, null, null);
        clientes.save(cliente);
        var oyente = new Oyente();
        conectar(token(admin), oyente).subscribe("/topic/admin/cuenta", oyente);
        var t = token(vendedor);
        String mensaje = null;
        for (int i = 0; i < 10 && mensaje == null; i++) {
            mvc.perform(con(t, post("/api/pagos"), "{\"clienteId\":%d,\"medio\":\"EFECTIVO\",\"importe\":5}".formatted(cliente.getId()))
                    .header("Idempotency-Key", UUID.randomUUID())).andExpect(status().isCreated());
            mensaje = oyente.mensajes.poll(1, TimeUnit.SECONDS);
        }
        assertThat(mensaje).isEqualTo("{\"clienteId\":" + cliente.getId() + "}");
    }

    @Test
    void elAdminRecibeLaAlertaDeUnaVentaFueraDeStock() throws Exception {
        vehiculos.save(new Vehiculo("AB123CD", null, vendedor));
        var soda = productos.save(new Producto("Soda", null, BigDecimal.TEN));
        var cliente = new Cliente(vendedor);
        cliente.actualizar("Kiosco", "5491155551234", "Calle 1", null, null, null);
        clientes.save(cliente);
        var oyente = new Oyente();
        conectar(token(admin), oyente).subscribe("/topic/admin/alertas", oyente);
        var t = token(vendedor);
        String mensaje = null;
        for (int i = 0; i < 10 && mensaje == null; i++) {
            mvc.perform(con(t, post("/api/ventas"), """
                    {"clienteId":%d,"items":[{"productoId":%d,"cantidad":2}],
                     "cobro":{"total":20,"medio":"EFECTIVO","incluirDeuda":false,"pagado":0,"confirmarSinStock":true}}"""
                    .formatted(cliente.getId(), soda.getId())).header("Idempotency-Key", UUID.randomUUID()))
                    .andExpect(status().isCreated());
            mensaje = oyente.mensajes.poll(1, TimeUnit.SECONDS);
        }
        assertThat(mensaje).contains("\"vendedor\":\"Beto\"", "\"producto\":\"Soda\"", "\"cantidad\":2");
    }

    /** El pedido le llega al vendedor de destino y a nadie más. */
    @Test
    void elPaseDeUnClienteLeLlegaSoloAQuienLoRecibe() throws Exception {
        var caro = crearUsuario("Caro", "caro-tr@test.com", Rol.VENDEDOR);
        var dani = crearUsuario("Dani", "dani-tr@test.com", Rol.VENDEDOR);
        var cliente = new Cliente(vendedor);
        cliente.actualizar("Kiosco", "5491155551234", "Calle 1", null, null, null);
        clientes.save(cliente);
        var destino = new Oyente();
        var ajeno = new Oyente();
        conectar(token(caro), destino).subscribe("/user/queue/transferencias", destino);
        conectar(token(dani), ajeno).subscribe("/user/queue/transferencias", ajeno);
        var t = token(vendedor);
        String mensaje = null;
        for (int i = 0; i < 10 && mensaje == null; i++) {
            var r = mvc.perform(con(t, post("/api/transferencias"),
                            "{\"clienteId\":%d,\"vendedorId\":%d}".formatted(cliente.getId(), caro.getId()))
                            .header("Idempotency-Key", UUID.randomUUID())).andExpect(status().isCreated()).andReturn();
            mensaje = destino.mensajes.poll(1, TimeUnit.SECONDS);
            var id = json.readTree(r.getResponse().getContentAsString()).get("id").asLong();
            mvc.perform(con(t, post("/api/transferencias/" + id + "/cancelar"))).andExpect(status().isOk());
        }
        assertThat(mensaje).isEqualTo("{\"texto\":\"Beto te quiere pasar a Kiosco\"}");
        assertThat(ajeno.mensajes.poll(300, TimeUnit.MILLISECONDS)).isNull();
    }

    @Test
    void elVendedorNoPuedeEscucharCanalesDelAdmin() throws Exception {
        for (var destino : new String[]{"/topic/admin/stock", "/topic/admin/alertas", "/topic/admin/cuenta", "/topic/admin/transferencias", "/topic/**", "/topic/admin", "/queue/x"}) {
            var oyente = new Oyente();
            conectar(token(vendedor), oyente).subscribe(destino, oyente);
            oyente.cortada.get(5, TimeUnit.SECONDS);
            assertThat(oyente.mensajes).isEmpty();
        }
    }

    @Test
    void sinTokenValidoNoConecta() {
        assertThatThrownBy(() -> conectar("a.b.c", new Oyente())).isNotNull();
    }

    @Test
    void desactivarAlUsuarioCortaSuConexion() throws Exception {
        var oyente = new Oyente();
        conectar(token(vendedor), oyente);
        mvc.perform(con(token(admin), patch("/api/usuarios/" + vendedor.getId() + "/estado"), "{\"activo\":false}"))
                .andExpect(status().isOk());
        oyente.cortada.get(5, TimeUnit.SECONDS);
    }

    private StompSession conectar(String token, Oyente oyente) throws Exception {
        var cliente = new WebSocketStompClient(new StandardWebSocketClient());
        var headers = new StompHeaders();
        headers.add("Authorization", "Bearer " + token);
        return cliente.connectAsync("ws://localhost:" + puerto + "/ws", new WebSocketHttpHeaders(), headers, oyente)
                .get(5, TimeUnit.SECONDS);
    }
}
