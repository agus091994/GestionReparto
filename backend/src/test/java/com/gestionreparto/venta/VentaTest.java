package com.gestionreparto.venta;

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
import java.util.ArrayList;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Pedidos, ventas, cobros y cuenta corriente. La soda vale 1000 y el agua 500; hay 100 de cada una. */
class VentaTest extends PruebaIntegracion {

    private static final LocalDate HOY = LocalDate.now(ZoneId.of("America/Argentina/Buenos_Aires"));

    @Autowired ClienteRepository clientes;
    @Autowired ProductoRepository productos;
    @Autowired VehiculoRepository vehiculos;

    private String tVendedor;
    private String tAdmin;
    private Usuario otro;
    private String tOtro;
    private Long cliente;
    private Long soda;
    private Long agua;
    private Long camion;

    @BeforeEach
    void preparar() throws Exception {
        otro = crearUsuario("Caro", "caro-ve@test.com", Rol.VENDEDOR);
        tVendedor = token(vendedor);
        tAdmin = token(admin);
        tOtro = token(otro);
        camion = vehiculos.save(new Vehiculo("AB123CD", null, vendedor)).getId();
        soda = productos.save(new Producto("Soda", null, new BigDecimal("1000"))).getId();
        agua = productos.save(new Producto("Agua", null, new BigDecimal("500"))).getId();
        jdbc.update("INSERT INTO stock_vehiculo VALUES (?, ?, 100), (?, ?, 100)", camion, soda, camion, agua);
        cliente = cliente(vendedor);
    }

    // --- Deuda ---

    @Test
    void debia5000Compra10000Paga12000QuedaDebiendo3000() throws Exception {
        saldo("5000");
        var boleta = leer(vender(item(soda, 10), "10000", true, "12000").andExpect(status().isCreated()));
        assertThat(boleta.get("saldoAnterior").asInt()).isEqualTo(5000);
        assertThat(boleta.get("totalACobrar").asInt()).isEqualTo(15000);
        assertThat(boleta.get("pagado").asInt()).isEqualTo(12000);
        assertThat(boleta.get("saldoPosterior").asInt()).isEqualTo(3000);
        assertThat(boleta.get("vendedor").asString()).isEqualTo("Beto");
        assertThat(boleta.get("items").get(0).get("precio").asInt()).isEqualTo(1000);
        verSaldo("3000");
        // La deuda anterior no se contó como venta
        assertThat(jdbc.queryForObject("SELECT sum(total) FROM venta", BigDecimal.class)).isEqualByComparingTo("10000");
    }

    @Test
    void noSumarLaDeudaCambiaElCobroPeroNoElSaldo() throws Exception {
        saldo("5000");
        vender(item(soda, 1), "1000", false, "1000").andExpect(jsonPath("$.totalACobrar").value(1000))
                .andExpect(jsonPath("$.incluyeDeuda").value(false)).andExpect(jsonPath("$.saldoPosterior").value(5000));
        verSaldo("5000");
    }

    @Test
    void sinPagarQuedaTodoYPagarDeMasDejaSaldoAFavorQueSeDescuenta() throws Exception {
        vender(item(soda, 2), "2000", false, "0").andExpect(status().isCreated());
        verSaldo("2000");
        assertThat(contar("pago")).isZero();
        pagar("2700.50").andExpect(status().isCreated());
        verSaldo("-700.50");
        vender(item(soda, 1), "1000", true, "299.50").andExpect(jsonPath("$.totalACobrar").value(299.5))
                .andExpect(jsonPath("$.incluyeDeuda").value(false));
        verSaldo("0");
        mvc.perform(con(tVendedor, get("/api/clientes/" + cliente + "/cuenta"))).andExpect(jsonPath("$.items", hasSize(4)))
                .andExpect(jsonPath("$.items[0].tipo").value("PAGO")).andExpect(jsonPath("$.items[0].saldoResultante").value(0))
                .andExpect(jsonPath("$.items[3].tipo").value("VENTA")).andExpect(jsonPath("$.items[3].saldoResultante").value(2000));
    }

    @Test
    void validaPagosEImportes() throws Exception {
        pagar("0").andExpect(status().isBadRequest());
        pagar("-5").andExpect(status().isBadRequest());
        pagar("1.005").andExpect(status().isBadRequest());
        vender(item(soda, 1), "1000", false, "-1").andExpect(status().isBadRequest());
        vender(item(soda, 0), "0", false, "0").andExpect(status().isBadRequest());
        vender(item(soda, 1) + "," + item(soda, 1), "2000", false, "0").andExpect(status().isBadRequest());
        sinCambios();
    }

    @Test
    void listaDeudoresDeMayorAMenorConTotal() throws Exception {
        saldo("300");
        var ajeno = cliente(otro);
        jdbc.update("UPDATE cliente SET saldo = 900 WHERE id = ?", ajeno);
        mvc.perform(con(tVendedor, get("/api/deudores"))).andExpect(jsonPath("$.clientes", hasSize(1)))
                .andExpect(jsonPath("$.total").value(300));
        mvc.perform(con(tAdmin, get("/api/deudores"))).andExpect(jsonPath("$.clientes", hasSize(2)))
                .andExpect(jsonPath("$.total").value(1200)).andExpect(jsonPath("$.clientes[0].saldo").value(900));
    }

    // --- Stock ---

    @Test
    void sinStockPideConfirmacionYNoRegistraNadaHastaTenerla() throws Exception {
        var clave = UUID.randomUUID();
        vender(item(soda, 103) + "," + item(agua, 1), cobro("103500", false, "500", false, null), clave)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("SIN_STOCK"))
                .andExpect(jsonPath("$.faltantes", hasSize(1))).andExpect(jsonPath("$.faltantes[0].producto").value("Soda"))
                .andExpect(jsonPath("$.faltantes[0].stock").value(100)).andExpect(jsonPath("$.faltantes[0].cantidad").value(103));
        sinCambios();

        vender(item(soda, 103) + "," + item(agua, 1), cobro("103500", false, "500", true, "Estaban en otra caja"), clave)
                .andExpect(status().isCreated()).andExpect(jsonPath("$.fueraDeStock").value(true))
                .andExpect(jsonPath("$.motivoSinStock").value("Estaban en otra caja"));
        // El intento rechazado no gastó un número de boleta
        assertThat(jdbc.queryForObject("SELECT last_value - (SELECT id FROM venta) FROM venta_id_seq", Long.class)).isZero();
        assertThat(stock(soda)).isEqualTo(-3);
        assertThat(stock(agua)).isEqualTo(99);
        verSaldo("103000");
    }

    @Test
    void elStockSaleDelVehiculoDeQuienVendeYSinVehiculoNoSeVende() throws Exception {
        var ajeno = cliente(otro);
        mvc.perform(con(tOtro, post("/api/ventas"), venta(ajeno, item(soda, 1), cobro("1000", false, "0", false, null)))
                .header("Idempotency-Key", UUID.randomUUID())).andExpect(status().isConflict());
        vender(item(soda, 4), "4000", false, "0");
        assertThat(stock(soda)).isEqualTo(96);
        assertThat(jdbc.queryForObject("SELECT cantidad FROM movimiento_stock WHERE tipo = 'VENTA'", Integer.class)).isEqualTo(-4);
    }

    @Test
    void siElStockSeAgotaEntreDosVentasALaVezSoloUnaPasa() throws Exception {
        var estados = java.util.Collections.synchronizedList(new ArrayList<Integer>());
        enParalelo(5, i -> () -> estados.add(vender(item(soda, 100), "100000", false, "0").andReturn().getResponse().getStatus()));
        assertThat(estados).containsExactlyInAnyOrder(201, 409, 409, 409, 409);
        assertThat(stock(soda)).isZero();
        verSaldo("100000");
    }

    // --- Reintentos y concurrencia ---

    @Test
    void reintentarLaMismaVentaNoLaDuplicaAunqueCambieElGps() throws Exception {
        var clave = UUID.randomUUID();
        var base = venta(cliente, item(soda, 1), cobro("1000", false, "400", false, null));
        enParalelo(6, i -> () -> mvc.perform(con(tVendedor, post("/api/ventas"), base.replace("-34.6", "-34." + i))
                .header("Idempotency-Key", clave)).andExpect(status().isCreated()));
        assertThat(contar("venta")).isEqualTo(1);
        assertThat(stock(soda)).isEqualTo(99);
        verSaldo("600");
        vender(item(soda, 2), cobro("2000", false, "0", false, null), clave).andExpect(status().isConflict());
        verSaldo("600");
    }

    @Test
    void ventasYPagosSimultaneosNoPierdenStockNiSaldo() throws Exception {
        enParalelo(20, i -> i % 2 == 0
                ? () -> vender(item(soda, 1) + "," + item(agua, 1), "1500", true, "500").andExpect(status().isCreated())
                : () -> pagar("100").andExpect(status().isCreated()));
        assertThat(stock(soda)).isEqualTo(90);
        assertThat(stock(agua)).isEqualTo(90);
        verSaldo("9000"); // 10 ventas de 1500 - 10 pagos de 500 - 10 pagos de 100
        assertThat(jdbc.queryForObject("SELECT sum(importe) FROM movimiento_cuenta", BigDecimal.class)).isEqualByComparingTo("9000");
    }

    @Test
    void dosEntregasALaVezDelMismoPedidoDejanUnaSolaVenta() throws Exception {
        var pedido = pedir(item(soda, 1));
        var estados = java.util.Collections.synchronizedList(new ArrayList<Integer>());
        enParalelo(4, i -> () -> estados.add(entregar(pedido, "1000", "0").andReturn().getResponse().getStatus()));
        assertThat(estados).containsExactlyInAnyOrder(201, 409, 409, 409);
        assertThat(contar("venta")).isEqualTo(1);
        verSaldo("1000");
    }

    // --- Precios ---

    @Test
    void elPedidoRespetaSuPrecioYLaVentaNoCambiaDespues() throws Exception {
        var pedido = pedir(item(soda, 2));
        jdbc.update("UPDATE producto SET precio = 1300, activo = FALSE WHERE id = ?", soda);
        var boleta = leer(entregar(pedido, "2000", "0").andExpect(status().isCreated()));
        assertThat(boleta.get("total").asInt()).isEqualTo(2000);
        assertThat(boleta.get("pedidoId").asLong()).isEqualTo(pedido);
        jdbc.update("UPDATE producto SET precio = 9999, nombre = 'Otro' WHERE id = ?", soda);
        mvc.perform(con(tVendedor, get("/api/ventas/" + boleta.get("id")))).andExpect(jsonPath("$.items[0].precio").value(1000))
                .andExpect(jsonPath("$.items[0].producto").value("Soda"));
    }

    @Test
    void siElPrecioCambioMientrasVendiaSeAvisa() throws Exception {
        jdbc.update("UPDATE producto SET precio = 1300 WHERE id = ?", soda);
        vender(item(soda, 1), "1000", false, "1000").andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("TOTAL_CAMBIO"));
        sinCambios();
    }

    // --- Pedidos ---

    @Test
    void editarPedidoConservaLoAcordadoYUsaElPrecioDeHoyParaLoNuevo() throws Exception {
        var pedido = pedir(item(soda, 1));
        assertThat(stock(soda)).isEqualTo(100);
        verSaldo("0");
        jdbc.update("UPDATE producto SET precio = precio + 100");
        mvc.perform(con(tVendedor, put("/api/pedidos/" + pedido),
                        "{\"fechaEntrega\":\"%s\",\"items\":[%s,%s]}".formatted(HOY.plusDays(1), item(soda, 3), item(agua, 1))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(3600));
        mvc.perform(con(tVendedor, post("/api/pedidos/" + pedido + "/cancelar"))).andExpect(jsonPath("$.estado").value("CANCELADO"));
        entregar(pedido, "3600", "0").andExpect(status().isConflict());
        mvc.perform(con(tVendedor, post("/api/pedidos/" + pedido + "/cancelar"))).andExpect(status().isConflict());
    }

    @Test
    void elPedidoNoAceptaFechaPasadaYBloqueaLaBajaDelCliente() throws Exception {
        crearPedido(item(soda, 1), HOY.minusDays(1)).andExpect(status().isBadRequest());
        pedir(item(soda, 1));
        mvc.perform(con(tVendedor, delete("/api/clientes/" + cliente))).andExpect(status().isConflict());
    }

    @Test
    void alCambiarDeVendedorElPedidoPasaConElClienteYQuedaQuienHizoCadaCosa() throws Exception {
        var pedido = pedir(item(soda, 1));
        var venta = leer(vender(item(agua, 1), "500", false, "0")).get("id").asLong();
        jdbc.update("UPDATE cliente SET vendedor_id = ? WHERE id = ?", otro.getId(), cliente);
        var camion2 = vehiculos.save(new Vehiculo("AC999ZZ", null, otro)).getId();
        jdbc.update("INSERT INTO stock_vehiculo VALUES (?, ?, 5)", camion2, soda);

        entregar(pedido, "1000", "0").andExpect(status().isNotFound());
        mvc.perform(con(tVendedor, get("/api/pedidos"))).andExpect(jsonPath("$.items", hasSize(0)));
        mvc.perform(con(tAdmin, get("/api/pedidos?estado=PENDIENTE&vendedor=" + otro.getId()))).andExpect(jsonPath("$.items", hasSize(1)));
        mvc.perform(con(tOtro, post("/api/pedidos/" + pedido + "/entregar"), cobro("1000", false, "0", false, null))
                .header("Idempotency-Key", UUID.randomUUID())).andExpect(status().isCreated());
        mvc.perform(con(tOtro, get("/api/pedidos/" + pedido))).andExpect(jsonPath("$.creadoPor").value("Beto"))
                .andExpect(jsonPath("$.entregadoPor").value("Caro"));
        assertThat(stock(soda)).isEqualTo(100);
        // La venta anterior sigue siendo de Beto; Caro la ve en el historial del cliente
        mvc.perform(con(tOtro, get("/api/ventas/" + venta))).andExpect(jsonPath("$.vendedor").value("Beto"));
        mvc.perform(con(tVendedor, get("/api/ventas"))).andExpect(jsonPath("$.items", hasSize(1)));
        mvc.perform(con(tOtro, get("/api/clientes/" + cliente + "/historial"))).andExpect(jsonPath("$.items", hasSize(3)));
        mvc.perform(con(tVendedor, get("/api/clientes/" + cliente + "/historial"))).andExpect(status().isNotFound());
    }

    // --- Permisos ---

    @Test
    void nadieOperaConClientesAjenosNiElAdminVende() throws Exception {
        var pedido = pedir(item(soda, 1));
        var venta = leer(vender(item(agua, 1), "500", false, "0")).get("id").asLong();
        mvc.perform(con(tOtro, post("/api/ventas"), venta(cliente, item(soda, 1), cobro("1000", false, "0", false, null)))
                .header("Idempotency-Key", UUID.randomUUID())).andExpect(status().isNotFound());
        mvc.perform(con(tOtro, post("/api/pagos"), "{\"clienteId\":%d,\"medio\":\"EFECTIVO\",\"importe\":1}".formatted(cliente))
                .header("Idempotency-Key", UUID.randomUUID())).andExpect(status().isNotFound());
        for (var url : new String[]{"/api/pedidos/" + pedido, "/api/ventas/" + venta, "/api/clientes/" + cliente + "/cuenta"}) {
            mvc.perform(con(tOtro, get(url))).andExpect(status().isNotFound());
        }
        mvc.perform(con(tOtro, post("/api/pedidos/" + pedido + "/cancelar"))).andExpect(status().isNotFound());
        mvc.perform(con(tOtro, get("/api/ventas?vendedor=" + vendedor.getId()))).andExpect(jsonPath("$.items", hasSize(0)));
        mvc.perform(con(tAdmin, post("/api/ventas"), venta(cliente, item(soda, 1), cobro("1000", false, "0", false, null)))
                .header("Idempotency-Key", UUID.randomUUID())).andExpect(status().isForbidden());
        mvc.perform(con(tVendedor, post("/api/ventas/" + venta + "/anular"), "{\"motivo\":\"x\"}")).andExpect(status().isForbidden());
        verSaldo("500");
    }

    // --- Anulaciones y listados ---

    @Test
    void anularUnaVentaDeshaceStockDeudaPagoYPedido() throws Exception {
        saldo("5000");
        var pedido = pedir(item(soda, 3));
        var venta = leer(entregar(pedido, "3000", "1000")).get("id").asLong();
        verSaldo("7000");
        mvc.perform(con(tAdmin, post("/api/ventas/" + venta + "/anular"), "{\"motivo\":\" \"}")).andExpect(status().isBadRequest());
        mvc.perform(con(tAdmin, post("/api/ventas/" + venta + "/anular"), "{\"motivo\":\"Mal cargada\"}")).andExpect(status().isOk())
                .andExpect(jsonPath("$.anuladaPor").value("Ana")).andExpect(jsonPath("$.vendedor").value("Beto"));
        verSaldo("5000");
        assertThat(stock(soda)).isEqualTo(100);
        mvc.perform(con(tAdmin, post("/api/ventas/" + venta + "/anular"), "{\"motivo\":\"Otra\"}")).andExpect(status().isConflict());
        verSaldo("5000");
        entregar(pedido, "3000", "0").andExpect(status().isCreated());
        verSaldo("8000");
    }

    @Test
    void anularPagoSueltoPeroNoElDeUnaVenta() throws Exception {
        saldo("500");
        var pago = leer(pagar("200")).get("id").asLong();
        vender(item(agua, 1), "500", false, "500");
        var deVenta = jdbc.queryForObject("SELECT id FROM pago WHERE venta_id IS NOT NULL", Long.class);
        mvc.perform(con(tAdmin, post("/api/pagos/" + deVenta + "/anular"), "{\"motivo\":\"x\"}")).andExpect(status().isConflict());
        mvc.perform(con(tVendedor, post("/api/pagos/" + pago + "/anular"), "{\"motivo\":\"x\"}")).andExpect(status().isForbidden());
        mvc.perform(con(tAdmin, post("/api/pagos/" + pago + "/anular"), "{\"motivo\":\"x\"}")).andExpect(status().isOk());
        mvc.perform(con(tAdmin, post("/api/pagos/" + pago + "/anular"), "{\"motivo\":\"x\"}")).andExpect(status().isConflict());
        verSaldo("500");
    }

    @Test
    void elControlDelDiaSeparaEfectivoDeElectronico() throws Exception {
        vender(item(soda, 2), "2000", false, "1500");
        vender(item(soda, 1), cobro("1000", false, "1000", false, null).replace("EFECTIVO", "ELECTRONICO"), UUID.randomUUID())
                .andExpect(status().isCreated()).andExpect(jsonPath("$.medio").value("ELECTRONICO"));
        var anulada = leer(vender(item(soda, 1), "1000", false, "1000")).get("id").asLong();
        mvc.perform(con(tAdmin, post("/api/ventas/" + anulada + "/anular"), "{\"motivo\":\"Error\"}")).andExpect(status().isOk());
        pagar("200").andExpect(jsonPath("$.medio").value("EFECTIVO"));
        jdbc.update("UPDATE pago SET medio = NULL WHERE importe = 200"); // como los de antes
        mvc.perform(con(tVendedor, get("/api/control-dia"))).andExpect(jsonPath("$.ventas").value(2))
                .andExpect(jsonPath("$.vendido").value(3000)).andExpect(jsonPath("$.cobrado").value(2700))
                .andExpect(jsonPath("$.efectivo").value(1500)).andExpect(jsonPath("$.electronico").value(1000))
                .andExpect(jsonPath("$.sinIndicar").value(200)).andExpect(jsonPath("$.fecha").value(HOY.toString()));
        mvc.perform(con(tVendedor, get("/api/control-dia?fecha=" + HOY.minusDays(1)))).andExpect(jsonPath("$.vendido").value(0));
        mvc.perform(con(tAdmin, get("/api/control-dia"))).andExpect(jsonPath("$.vendido").value(3000));
        // Un vendedor no ve lo de otro aunque lo pida
        mvc.perform(con(tOtro, get("/api/control-dia?vendedor=" + vendedor.getId()))).andExpect(jsonPath("$.vendido").value(0));
    }

    @Test
    void siPagoAlgoHayQueIndicarElMedio() throws Exception {
        var sinMedio = cobro("1000", false, "1000", false, null).replace("\"EFECTIVO\"", "null");
        vender(item(soda, 1), sinMedio, UUID.randomUUID()).andExpect(status().isBadRequest());
        mvc.perform(con(tVendedor, post("/api/pagos"), "{\"clienteId\":%d,\"importe\":5}".formatted(cliente))
                .header("Idempotency-Key", UUID.randomUUID())).andExpect(status().isBadRequest());
        sinCambios();
        vender(item(soda, 1), sinMedio.replace("\"pagado\":1000", "\"pagado\":0"), UUID.randomUUID())
                .andExpect(status().isCreated()).andExpect(jsonPath("$.medio").value(org.hamcrest.Matchers.nullValue()));
    }

    @Test
    void filtraVentasYPagosPorDiaLocalYVendedor() throws Exception {
        vender(item(soda, 1), "1000", false, "1000");
        // 23:30 de ayer en Argentina ya es hoy en UTC
        jdbc.update("UPDATE venta SET fecha = ?", HOY.atStartOfDay(ZoneId.of("America/Argentina/Buenos_Aires")).minusMinutes(30).toOffsetDateTime());
        vender(item(soda, 1), "1000", false, "0");
        mvc.perform(con(tAdmin, get("/api/ventas?desde=" + HOY + "&hasta=" + HOY))).andExpect(jsonPath("$.items", hasSize(1)));
        mvc.perform(con(tAdmin, get("/api/ventas?hasta=" + HOY.minusDays(1)))).andExpect(jsonPath("$.items", hasSize(1)));
        mvc.perform(con(tAdmin, get("/api/ventas?vendedor=" + otro.getId()))).andExpect(jsonPath("$.items", hasSize(0)));
        mvc.perform(con(tAdmin, get("/api/pagos?desde=" + HOY + "&vendedor=" + vendedor.getId()))).andExpect(jsonPath("$.items", hasSize(1)));
    }

    // --- Ayudas ---

    private interface Tarea {
        Callable<?> crear(int numero);
    }

    private void enParalelo(int veces, Tarea tarea) throws Exception {
        try (var hilos = Executors.newFixedThreadPool(veces)) {
            var tareas = new ArrayList<Callable<Object>>();
            for (int i = 0; i < veces; i++) {
                tareas.add(tarea.crear(i)::call);
            }
            for (var f : hilos.invokeAll(tareas)) {
                f.get();
            }
        }
    }

    private Long cliente(Usuario v) {
        var c = new Cliente(v);
        c.actualizar("Almacén", "5491155551234", "Calle 1", null, null, null);
        return clientes.save(c).getId();
    }

    private void saldo(String valor) {
        jdbc.update("UPDATE cliente SET saldo = ? WHERE id = ?", new BigDecimal(valor), cliente);
    }

    private void verSaldo(String esperado) {
        assertThat(jdbc.queryForObject("SELECT saldo FROM cliente WHERE id = ?", BigDecimal.class, cliente))
                .isEqualByComparingTo(esperado);
    }

    private int stock(Long producto) {
        return jdbc.queryForObject("SELECT cantidad FROM stock_vehiculo WHERE vehiculo_id = ? AND producto_id = ?",
                Integer.class, camion, producto);
    }

    private int contar(String tabla) {
        return jdbc.queryForObject("SELECT count(*) FROM " + tabla, Integer.class);
    }

    private void sinCambios() {
        for (var tabla : new String[]{"venta", "venta_item", "pago", "movimiento_cuenta", "movimiento_stock", "idempotencia"}) {
            assertThat(contar(tabla)).as(tabla).isZero();
        }
        assertThat(stock(soda)).isEqualTo(100);
        verSaldo("0");
    }

    private JsonNode leer(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString());
    }

    private static String item(Long producto, int cantidad) {
        return "{\"productoId\":%d,\"cantidad\":%d}".formatted(producto, cantidad);
    }

    private static String cobro(String total, boolean deuda, String pagado, boolean confirmar, String motivo) {
        return """
                {"total":%s,"medio":"EFECTIVO","incluirDeuda":%s,"pagado":%s,"confirmarSinStock":%s,"motivoSinStock":%s,"latitud":-34.6,"longitud":-58.4}
                """.formatted(total, deuda, pagado, confirmar, motivo == null ? null : "\"" + motivo + "\"");
    }

    private static String venta(Long cliente, String items, String cobro) {
        return "{\"clienteId\":%d,\"items\":[%s],\"cobro\":%s}".formatted(cliente, items, cobro);
    }

    private ResultActions vender(String items, String total, boolean deuda, String pagado) throws Exception {
        return vender(items, cobro(total, deuda, pagado, false, null), UUID.randomUUID());
    }

    private ResultActions vender(String items, String cobro, UUID clave) throws Exception {
        return mvc.perform(con(tVendedor, post("/api/ventas"), venta(cliente, items, cobro)).header("Idempotency-Key", clave));
    }

    private ResultActions pagar(String importe) throws Exception {
        return mvc.perform(con(tVendedor, post("/api/pagos"), "{\"clienteId\":%d,\"medio\":\"EFECTIVO\",\"importe\":%s}".formatted(cliente, importe))
                .header("Idempotency-Key", UUID.randomUUID()));
    }

    private ResultActions crearPedido(String items, LocalDate fecha) throws Exception {
        return mvc.perform(con(tVendedor, post("/api/pedidos"),
                "{\"clienteId\":%d,\"fechaEntrega\":\"%s\",\"items\":[%s]}".formatted(cliente, fecha, items))
                .header("Idempotency-Key", UUID.randomUUID()));
    }

    private Long pedir(String items) throws Exception {
        return leer(crearPedido(items, HOY).andExpect(status().isCreated())).get("id").asLong();
    }

    private ResultActions entregar(Long pedido, String total, String pagado) throws Exception {
        return mvc.perform(con(tVendedor, post("/api/pedidos/" + pedido + "/entregar"), cobro(total, false, pagado, false, null))
                .header("Idempotency-Key", UUID.randomUUID()));
    }
}
