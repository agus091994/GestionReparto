package com.gestionreparto.auth;

import com.gestionreparto.PruebaIntegracion;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AuthTest extends PruebaIntegracion {

    @Test
    void loginDevuelveTokenYCookieProtegida() throws Exception {
        var r = login(" BETO@test.com ", PASSWORD);
        assertThat(r.getResponse().getStatus()).isEqualTo(200);
        var cookie = r.getResponse().getCookie(AuthController.COOKIE);
        assertThat(cookie.isHttpOnly()).isTrue();
        assertThat(cookie.getSecure()).isTrue();
        assertThat(r.getResponse().getHeader("Set-Cookie")).contains("SameSite=Strict");
        assertThat(r.getResponse().getContentAsString()).doesNotContain("password", cookie.getValue());
        mvc.perform(con(tokenDe(r), get("/api/auth/yo"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Beto")).andExpect(jsonPath("$.rol").value("VENDEDOR"));
    }

    @Test
    void credencialesMalasDanElMismoErrorExistaONoElEmail() throws Exception {
        var existente = login("beto@test.com", "otra-clave");
        var inexistente = login("nadie@test.com", "otra-clave");
        assertThat(existente.getResponse().getStatus()).isEqualTo(401);
        assertThat(inexistente.getResponse().getContentAsString()).isEqualTo(existente.getResponse().getContentAsString());
    }

    @Test
    void bloqueaDespuesDeCincoFallos() throws Exception {
        crearUsuario("Caro", "caro@test.com", com.gestionreparto.usuario.Rol.VENDEDOR);
        for (int i = 0; i < 5; i++) {
            assertThat(login("caro@test.com", "mala").getResponse().getStatus()).isEqualTo(401);
        }
        assertThat(login("caro@test.com", PASSWORD).getResponse().getStatus()).isEqualTo(429);
    }

    @Test
    void sinTokenOConTokenInvalidoDa401() throws Exception {
        mvc.perform(get("/api/auth/yo")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Iniciá sesión para continuar"));
        mvc.perform(con("a.b.c", get("/api/auth/yo"))).andExpect(status().isUnauthorized());
    }

    @Test
    void refreshRotaYElReusoTardioCierraTodasLasSesiones() throws Exception {
        var primera = login("beto@test.com", PASSWORD).getResponse().getCookie(AuthController.COOKIE);
        var segunda = refresh(primera).andExpect(status().isOk()).andReturn().getResponse().getCookie(AuthController.COOKIE);
        assertThat(segunda.getValue()).isNotEqualTo(primera.getValue());
        // Dentro del margen (dos pestañas a la vez) sigue sirviendo
        refresh(primera).andExpect(status().isOk());

        jdbc.update("UPDATE refresh_token SET rotado_en = rotado_en - interval '1 minute' WHERE rotado_en IS NOT NULL");
        refresh(primera).andExpect(status().isUnauthorized());
        refresh(segunda).andExpect(status().isUnauthorized());
    }

    @Test
    void refreshVencidoOAusenteDa401() throws Exception {
        var cookie = login("beto@test.com", PASSWORD).getResponse().getCookie(AuthController.COOKIE);
        jdbc.update("UPDATE refresh_token SET vence_en = now() - interval '1 second'");
        refresh(cookie).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/refresh")).andExpect(status().isUnauthorized());
    }

    @Test
    void logoutInvalidaLaSesion() throws Exception {
        var cookie = login("beto@test.com", PASSWORD).getResponse().getCookie(AuthController.COOKIE);
        mvc.perform(post("/api/auth/logout").cookie(cookie)).andExpect(status().isNoContent())
                .andExpect(cookie().maxAge(AuthController.COOKIE, 0));
        refresh(cookie).andExpect(status().isUnauthorized());
    }

    private ResultActions refresh(Cookie cookie) throws Exception {
        return mvc.perform(post("/api/auth/refresh").cookie(new Cookie(cookie.getName(), cookie.getValue())));
    }
}
