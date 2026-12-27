package com.gestionreparto.comun;

import com.gestionreparto.PruebaIntegracion;
import org.junit.jupiter.api.Test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class NegocioTest extends PruebaIntegracion {

    @Test
    void devuelveElNombreConfiguradoSoloConSesion() throws Exception {
        mvc.perform(get("/api/negocio")).andExpect(status().isUnauthorized());
        mvc.perform(con(token(vendedor), get("/api/negocio"))).andExpect(jsonPath("$.nombre").value("Distribuidora Ñandú"));
    }
}
