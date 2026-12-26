package com.gestionreparto.usuario;

import com.gestionreparto.PruebaIntegracion;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class UsuarioTest extends PruebaIntegracion {

    private static final String NUEVO =
            "{\"nombre\":\"Dani\",\"email\":\"Dani@Test.com\",\"password\":\"clave-larga\",\"rol\":\"VENDEDOR\"}";

    @Test
    void adminCreaUsuarioConPasswordHasheada() throws Exception {
        mvc.perform(con(token(admin), post("/api/usuarios"), NUEVO)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("dani@test.com"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
        assertThat(usuarios.findByEmail("dani@test.com").orElseThrow().getPasswordHash()).startsWith("$2");
        assertThat(login("dani@test.com", "clave-larga").getResponse().getStatus()).isEqualTo(200);
    }

    @Test
    void vendedorNoPuedeGestionarUsuarios() throws Exception {
        var t = token(vendedor);
        mvc.perform(con(t, get("/api/usuarios"))).andExpect(status().isForbidden());
        mvc.perform(con(t, post("/api/usuarios"), NUEVO)).andExpect(status().isForbidden());
        mvc.perform(con(t, put("/api/usuarios/" + vendedor.getId()),
                "{\"nombre\":\"Beto\",\"email\":\"beto@test.com\",\"rol\":\"ADMIN\"}")).andExpect(status().isForbidden());
        mvc.perform(con(t, patch("/api/usuarios/" + admin.getId() + "/estado"), "{\"activo\":false}"))
                .andExpect(status().isForbidden());
        assertThat(usuarios.findById(vendedor.getId()).orElseThrow().getRol()).isEqualTo(Rol.VENDEDOR);
    }

    @Test
    void validaDatosYEmailRepetido() throws Exception {
        var t = token(admin);
        mvc.perform(con(t, post("/api/usuarios"),
                        "{\"nombre\":\"\",\"email\":\"no-es-email\",\"password\":\"corta\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.nombre").exists()).andExpect(jsonPath("$.campos.email").exists())
                .andExpect(jsonPath("$.campos.password").exists()).andExpect(jsonPath("$.campos.rol").exists());
        mvc.perform(con(t, post("/api/usuarios"), NUEVO.replace("Dani@Test.com", "BETO@test.com")))
                .andExpect(status().isConflict());
        mvc.perform(con(t, post("/api/usuarios"), NUEVO.replace("clave-larga", "ñ".repeat(40))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void desactivarCortaElAccesoAlInstante() throws Exception {
        var sesion = login("beto@test.com", PASSWORD);
        var cookie = sesion.getResponse().getCookie("refresh_token");
        mvc.perform(con(token(admin), patch("/api/usuarios/" + vendedor.getId() + "/estado"), "{\"activo\":false}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.activo").value(false));
        mvc.perform(con(tokenDe(sesion), get("/api/auth/yo"))).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/refresh").cookie(new Cookie("refresh_token", cookie.getValue())))
                .andExpect(status().isUnauthorized());
        assertThat(login("beto@test.com", PASSWORD).getResponse().getStatus()).isEqualTo(401);
    }

    @Test
    void cambiarPasswordCierraLasSesionesYEditarSinPasswordLaConserva() throws Exception {
        var cookie = login("beto@test.com", PASSWORD).getResponse().getCookie("refresh_token");
        var t = token(admin);
        var url = "/api/usuarios/" + vendedor.getId();
        mvc.perform(con(t, put(url), "{\"nombre\":\"Beto B\",\"email\":\"beto@test.com\",\"rol\":\"VENDEDOR\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.nombre").value("Beto B"));
        assertThat(login("beto@test.com", PASSWORD).getResponse().getStatus()).isEqualTo(200);

        mvc.perform(con(t, put(url), "{\"nombre\":\"Beto\",\"email\":\"beto@test.com\",\"rol\":\"VENDEDOR\",\"password\":\"clave-nueva\"}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/auth/refresh").cookie(new Cookie("refresh_token", cookie.getValue())))
                .andExpect(status().isUnauthorized());
        assertThat(login("beto@test.com", "clave-nueva").getResponse().getStatus()).isEqualTo(200);
    }

    @Test
    void adminNoPuedeBloquearseASiMismo() throws Exception {
        var t = token(admin);
        mvc.perform(con(t, patch("/api/usuarios/" + admin.getId() + "/estado"), "{\"activo\":false}"))
                .andExpect(status().isConflict());
        mvc.perform(con(t, put("/api/usuarios/" + admin.getId()),
                "{\"nombre\":\"Ana\",\"email\":\"ana@test.com\",\"rol\":\"VENDEDOR\"}")).andExpect(status().isConflict());
    }

    @Test
    void listaDeVendedoresSoloMuestraActivosSinEmail() throws Exception {
        var inactivo = crearUsuario("Zoe", "zoe@test.com", Rol.VENDEDOR);
        inactivo.setActivo(false);
        usuarios.save(inactivo);
        mvc.perform(con(token(vendedor), get("/api/vendedores"))).andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1))).andExpect(jsonPath("$[0].nombre").value("Beto"))
                .andExpect(jsonPath("$[0].email").doesNotExist());
    }
}
