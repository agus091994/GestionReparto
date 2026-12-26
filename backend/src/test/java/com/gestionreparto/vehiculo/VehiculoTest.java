package com.gestionreparto.vehiculo;

import com.gestionreparto.PruebaIntegracion;
import com.gestionreparto.producto.Producto;
import com.gestionreparto.producto.ProductoRepository;
import com.gestionreparto.usuario.Rol;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class VehiculoTest extends PruebaIntegracion {

    @Autowired VehiculoRepository vehiculos;
    @Autowired ProductoRepository productos;

    private String tAdmin;
    private Vehiculo camion;
    private Long soda;
    private Long agua;

    @BeforeEach
    void preparar() throws Exception {
        tAdmin = token(admin);
        camion = vehiculos.save(new Vehiculo("ab 123-cd", "Camión", vendedor));
        soda = productos.save(new Producto("Soda", null, BigDecimal.TEN)).getId();
        agua = productos.save(new Producto("Agua", null, BigDecimal.TEN)).getId();
    }

    @Test
    void elVendedorSoloVeSuPropioStock() throws Exception {
        mover("CARGA", item(soda, 10), null).andExpect(status().isOk());
        var t = token(vendedor);
        mvc.perform(con(t, get("/api/mi-vehiculo/stock"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.patente").value("AB123CD")).andExpect(jsonPath("$.items[0].cantidad").value(10));
        var url = "/api/vehiculos/" + camion.getId();
        mvc.perform(con(t, get("/api/vehiculos"))).andExpect(status().isForbidden());
        mvc.perform(con(t, get(url + "/stock"))).andExpect(status().isForbidden());
        mvc.perform(con(t, post(url + "/movimientos"), cuerpo("CARGA", item(soda, 5), null))
                .header("Idempotency-Key", UUID.randomUUID())).andExpect(status().isForbidden());
        assertThat(cantidad(soda)).isEqualTo(10);

        var sinVehiculo = crearUsuario("Caro", "caro-v@test.com", Rol.VENDEDOR);
        mvc.perform(con(token(sinVehiculo), get("/api/mi-vehiculo/stock"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.patente").doesNotExist()).andExpect(jsonPath("$.items", hasSize(0)));
    }

    @Test
    void cargaDevolucionYAjusteDejanMovimientos() throws Exception {
        mover("CARGA", item(soda, 10) + "," + item(agua, 4), null).andExpect(jsonPath("$", hasSize(2)));
        mover("DEVOLUCION", item(soda, 2), "Envase fallado").andExpect(status().isOk());
        mover("AJUSTE", item(soda, -15), "Rotura").andExpect(status().isOk());
        assertThat(cantidad(soda)).isEqualTo(-3);
        mvc.perform(con(tAdmin, get("/api/vehiculos/" + camion.getId() + "/movimientos?producto=" + soda)))
                .andExpect(jsonPath("$.items", hasSize(3))).andExpect(jsonPath("$.hayMas").value(false))
                .andExpect(jsonPath("$.items[0].tipo").value("AJUSTE")).andExpect(jsonPath("$.items[0].cantidad").value(-15))
                .andExpect(jsonPath("$.items[0].stockResultante").value(-3)).andExpect(jsonPath("$.items[0].usuario").value("Ana"))
                .andExpect(jsonPath("$.items[1].stockResultante").value(12));
        mvc.perform(con(tAdmin, get("/api/vehiculos"))).andExpect(jsonPath("$[0].unidades").value(1))
                .andExpect(jsonPath("$[0].productosEnNegativo").value(1));
    }

    @Test
    void laDescargaRestaPeroNoDejaNegativo() throws Exception {
        mover("CARGA", item(soda, 10) + "," + item(agua, 5), null);
        mover("DESCARGA", item(soda, 4) + "," + item(agua, 5), null).andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1))).andExpect(jsonPath("$[0].cantidad").value(6));
        mover("DESCARGA", item(agua, 1) + "," + item(soda, 1), null).andExpect(status().isConflict());
        mover("DESCARGA", item(soda, -1), null).andExpect(status().isBadRequest());
        assertThat(cantidad(soda)).isEqualTo(6);
        assertThat(cantidad(agua)).isZero();
        assertThat(jdbc.queryForObject("SELECT cantidad FROM movimiento_stock WHERE tipo = 'DESCARGA' AND producto_id = ?",
                Integer.class, soda)).isEqualTo(-4);
    }

    @Test
    void rechazaMovimientosNoValidosSinTocarNada() throws Exception {
        mover("CARGA", item(soda, -1), null).andExpect(status().isBadRequest());
        mover("CARGA", item(soda, 0), null).andExpect(status().isBadRequest());
        mover("CARGA", item(soda, 1) + "," + item(soda, 2), null).andExpect(status().isBadRequest());
        mover("CARGA", item(soda, 1) + "," + item(9999L, 2), null).andExpect(status().isBadRequest());
        mover("AJUSTE", item(soda, 1), " ").andExpect(status().isBadRequest());
        mover("VENTA", item(soda, 1), null).andExpect(status().isBadRequest());
        mover("CARGA", "", null).andExpect(status().isBadRequest());
        mvc.perform(con(tAdmin, post("/api/vehiculos/" + camion.getId() + "/movimientos"), cuerpo("CARGA", item(soda, 1), null)))
                .andExpect(status().isBadRequest());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM movimiento_stock", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM idempotencia", Integer.class)).isZero();
    }

    @Test
    void reintentarConLaMismaClaveNoDuplica() throws Exception {
        var clave = UUID.randomUUID();
        enParalelo(5, () -> mover("CARGA", item(soda, 10), null, clave).andExpect(status().isOk()));
        assertThat(cantidad(soda)).isEqualTo(10);
        mover("CARGA", item(soda, 11), null, clave).andExpect(status().isConflict());
        assertThat(cantidad(soda)).isEqualTo(10);
    }

    @Test
    void movimientosSimultaneosNoSePierdenNiSeTraban() throws Exception {
        enParalelo(20, () -> mover("CARGA", item(agua, 1) + "," + item(soda, 1), null).andExpect(status().isOk()));
        enParalelo(20, () -> mover("CARGA", item(soda, 1) + "," + item(agua, 1), null).andExpect(status().isOk()));
        assertThat(cantidad(soda)).isEqualTo(40);
        assertThat(cantidad(agua)).isEqualTo(40);
        assertThat(jdbc.queryForObject("SELECT count(DISTINCT stock_resultante) FROM movimiento_stock WHERE producto_id = ?",
                Integer.class, soda)).isEqualTo(40);
    }

    @Test
    void unVehiculoPorVendedorYPatenteUnica() throws Exception {
        var otro = crearUsuario("Caro", "caro-w@test.com", Rol.VENDEDOR);
        crear("AB123CD", null).andExpect(status().isConflict());
        crear("AC999ZZ", vendedor.getId()).andExpect(status().isConflict());
        crear("AC999ZZ", admin.getId()).andExpect(status().isBadRequest());
        crear("AC999ZZ", otro.getId()).andExpect(status().isCreated()).andExpect(jsonPath("$.vendedor").value("Caro"));
        // Editar sin cambiar vendedor ni patente no choca consigo mismo
        mvc.perform(con(tAdmin, put("/api/vehiculos/" + camion.getId()),
                        "{\"patente\":\"AB123CD\",\"descripcion\":\"Nueva\",\"vendedorId\":" + vendedor.getId() + "}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.descripcion").value("Nueva"));
    }

    @Test
    void soloSeDesactivaVacioYLiberaAlVendedor() throws Exception {
        var url = "/api/vehiculos/" + camion.getId() + "/estado";
        mover("CARGA", item(soda, 1), null);
        mvc.perform(con(tAdmin, patch(url), "{\"activo\":false}")).andExpect(status().isConflict());
        mover("AJUSTE", item(soda, -1), "Vaciado");
        mvc.perform(con(tAdmin, patch(url), "{\"activo\":false}")).andExpect(status().isOk())
                .andExpect(jsonPath("$.vendedor").doesNotExist());
        mover("CARGA", item(soda, 1), null).andExpect(status().isConflict());
    }

    private void enParalelo(int veces, Callable<?> accion) throws Exception {
        try (var hilos = Executors.newFixedThreadPool(veces)) {
            var tareas = new ArrayList<Callable<Object>>();
            for (int i = 0; i < veces; i++) {
                tareas.add(accion::call);
            }
            for (var f : hilos.invokeAll(tareas)) {
                f.get();
            }
        }
    }

    private int cantidad(Long producto) {
        return jdbc.queryForObject("SELECT cantidad FROM stock_vehiculo WHERE vehiculo_id = ? AND producto_id = ?",
                Integer.class, camion.getId(), producto);
    }

    private ResultActions crear(String patente, Long vendedorId) throws Exception {
        return mvc.perform(con(tAdmin, post("/api/vehiculos"),
                "{\"patente\":\"%s\",\"vendedorId\":%s}".formatted(patente, vendedorId)));
    }

    private ResultActions mover(String tipo, String items, String motivo) throws Exception {
        return mover(tipo, items, motivo, UUID.randomUUID());
    }

    private ResultActions mover(String tipo, String items, String motivo, UUID clave) throws Exception {
        return mvc.perform(con(tAdmin, post("/api/vehiculos/" + camion.getId() + "/movimientos"), cuerpo(tipo, items, motivo))
                .header("Idempotency-Key", clave));
    }

    private static String cuerpo(String tipo, String items, String motivo) {
        return "{\"tipo\":\"%s\",\"items\":[%s],\"motivo\":%s}"
                .formatted(tipo, items, motivo == null ? null : "\"" + motivo + "\"");
    }

    private static String item(Long producto, int cantidad) {
        return "{\"productoId\":%d,\"cantidad\":%d}".formatted(producto, cantidad);
    }
}
