package com.gestionreparto.cliente;

import com.gestionreparto.PruebaIntegracion;
import com.gestionreparto.usuario.Rol;
import com.gestionreparto.usuario.Usuario;
import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ClienteTest extends PruebaIntegracion {

    @Autowired ClienteRepository clientes;
    @Autowired TransactionTemplate transaccion;

    private Usuario otro;
    private String tVendedor;

    @BeforeEach
    void preparar() throws Exception {
        otro = crearUsuario("Caro", "caro-c@test.com", Rol.VENDEDOR);
        tVendedor = token(vendedor);
    }

    @Test
    void elVendedorCreaSiempreASuNombre() throws Exception {
        mvc.perform(con(tVendedor, post("/api/clientes"), datos("José Pérez", otro.getId()))).andExpect(status().isCreated())
                .andExpect(jsonPath("$.vendedor").value("Beto")).andExpect(jsonPath("$.telefono").value("5491155551234"))
                .andExpect(jsonPath("$.saldo").value(0));
    }

    @Test
    void elVendedorNoAccedeAClientesAjenos() throws Exception {
        var ajeno = guardar("Ajeno", otro, "0");
        guardar("Propio", vendedor, "0");
        var url = "/api/clientes/" + ajeno.getId();
        mvc.perform(con(tVendedor, get(url))).andExpect(status().isNotFound());
        mvc.perform(con(tVendedor, put(url), datos("Robado", null))).andExpect(status().isNotFound());
        mvc.perform(con(tVendedor, delete(url))).andExpect(status().isNotFound());
        mvc.perform(con(tVendedor, get("/api/clientes?vendedor=" + otro.getId()))).andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(1))).andExpect(jsonPath("$.items[0].nombre").value("Propio"));
        assertThat(clientes.findById(ajeno.getId()).orElseThrow().getNombre()).isEqualTo("Ajeno");
    }

    @Test
    void elAdminVeTodosFiltraYAsigna() throws Exception {
        guardar("Uno", vendedor, "0");
        guardar("Dos", otro, "0");
        var t = token(admin);
        mvc.perform(con(t, get("/api/clientes"))).andExpect(jsonPath("$.items", hasSize(2)));
        mvc.perform(con(t, get("/api/clientes?vendedor=" + otro.getId()))).andExpect(jsonPath("$.items", hasSize(1)));
        mvc.perform(con(t, post("/api/clientes"), datos("Tres", otro.getId()))).andExpect(status().isCreated())
                .andExpect(jsonPath("$.vendedor").value("Caro"));
        mvc.perform(con(t, post("/api/clientes"), datos("Sin", null))).andExpect(status().isBadRequest());
        mvc.perform(con(t, post("/api/clientes"), datos("Mal", admin.getId()))).andExpect(status().isBadRequest());
    }

    @Test
    void buscaSinTildesPorTelefonoYPorDeuda() throws Exception {
        guardar("José Núñez", vendedor, "500.50");
        guardar("Marta 100%", vendedor, "-10");
        buscar("jose nunez", 1);
        buscar("+54 9 11 5555-1234", 2);
        buscar("%", 1);
        buscar("nadie", 0);
        mvc.perform(con(tVendedor, get("/api/clientes?conDeuda=true"))).andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].saldo").value(500.5));
    }

    @Test
    void paginaDeACincuenta() throws Exception {
        for (int i = 0; i < 51; i++) {
            guardar("Cliente " + i, vendedor, "0");
        }
        mvc.perform(con(tVendedor, get("/api/clientes"))).andExpect(jsonPath("$.items", hasSize(50)))
                .andExpect(jsonPath("$.hayMas").value(true));
        mvc.perform(con(tVendedor, get("/api/clientes?pagina=1"))).andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.hayMas").value(false));
    }

    @Test
    void bajaLogicaSoloSinSaldoYReactivaElAdmin() throws Exception {
        var deudor = guardar("Deudor", vendedor, "1");
        mvc.perform(con(tVendedor, delete("/api/clientes/" + deudor.getId()))).andExpect(status().isConflict());

        var c = guardar("Al día", vendedor, "0");
        var url = "/api/clientes/" + c.getId();
        mvc.perform(con(tVendedor, delete(url))).andExpect(status().isNoContent());
        assertThat(clientes.findById(c.getId())).isPresent();
        mvc.perform(con(tVendedor, get(url))).andExpect(status().isNotFound());
        mvc.perform(con(tVendedor, post(url + "/reactivar"))).andExpect(status().isForbidden());
        var t = token(admin);
        mvc.perform(con(t, get("/api/clientes?inactivos=true"))).andExpect(jsonPath("$.items", hasSize(1)));
        mvc.perform(con(t, post(url + "/reactivar"))).andExpect(status().isOk());
        mvc.perform(con(tVendedor, get(url))).andExpect(status().isOk());
    }

    @Test
    void validaDatos() throws Exception {
        mvc.perform(con(tVendedor, post("/api/clientes"), "{\"latitud\":95}")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.nombre").exists()).andExpect(jsonPath("$.campos.latitud").exists());
        mvc.perform(con(tVendedor, post("/api/clientes"), datos("X", null).replace("5491155551234", "1155551234")))
                .andExpect(status().isBadRequest());
        mvc.perform(con(tVendedor, post("/api/clientes"), datos("X", null).replace("\"longitud\":-58.38", "\"longitud\":null")))
                .andExpect(status().isBadRequest());
    }

    /** Si cambia el saldo mientras alguien edita el teléfono, el saldo nuevo tiene que sobrevivir. */
    @Test
    void editarNoPisaElSaldo() {
        var id = guardar("Ana", vendedor, "0").getId();
        transaccion.executeWithoutResult(t -> {
            var c = clientes.findById(id).orElseThrow();
            jdbc.update("UPDATE cliente SET saldo = 700 WHERE id = ?", id);
            c.actualizar("Ana B", "5491155551234", "Calle 2", null, null, null);
        });
        var c = clientes.findById(id).orElseThrow();
        assertThat(c.getNombre()).isEqualTo("Ana B");
        assertThat(c.getSaldo()).isEqualByComparingTo(new BigDecimal("700"));
    }

    private void buscar(String texto, int esperados) throws Exception {
        mvc.perform(con(tVendedor, get("/api/clientes").param("buscar", texto))).andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(esperados)));
    }

    private Cliente guardar(String nombre, Usuario v, String saldo) {
        var c = new Cliente(v);
        c.actualizar(nombre, "5491155551234", "Calle 1", null, null, null);
        c = clientes.save(c);
        jdbc.update("UPDATE cliente SET saldo = ? WHERE id = ?", new BigDecimal(saldo), c.getId());
        return c;
    }

    private static String datos(String nombre, Long vendedorId) {
        return """
                {"nombre":"%s","telefono":"+54 9 11 5555-1234","direccion":"Calle 1","latitud":-34.6,"longitud":-58.38,"vendedorId":%s}
                """.formatted(nombre, vendedorId).replace("+54 9 11 5555-1234", "5491155551234");
    }
}
