package com.gestionreparto.producto;

import com.gestionreparto.PruebaIntegracion;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.util.Base64;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ProductoTest extends PruebaIntegracion {

    private static final String WEBP = "UklGRiIAAABXRUJQVlA4IBYAAAAwAQCdASoBAAEADsD+JaQAA3AAAAAA";

    @Autowired ProductoRepository productos;
    private String tAdmin;
    private Producto soda;

    @BeforeEach
    void preparar() throws Exception {
        tAdmin = token(admin);
        soda = productos.save(new Producto("Soda", null, new BigDecimal("1000")));
    }

    @Test
    void elVendedorSoloMira() throws Exception {
        var t = token(vendedor);
        var url = "/api/productos/" + soda.getId();
        mvc.perform(con(t, get("/api/productos"))).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)));
        mvc.perform(con(t, post("/api/productos"), "{\"nombre\":\"X\",\"precio\":1}")).andExpect(status().isForbidden());
        mvc.perform(con(t, put(url), "{\"nombre\":\"X\"}")).andExpect(status().isForbidden());
        mvc.perform(con(t, patch(url + "/precio"), "{\"precio\":1}")).andExpect(status().isForbidden());
        mvc.perform(con(t, patch(url + "/estado"), "{\"activo\":false}")).andExpect(status().isForbidden());
        mvc.perform(con(t, get(url + "/precios"))).andExpect(status().isForbidden());
        mvc.perform(con(t, delete(url + "/imagen"))).andExpect(status().isForbidden());
        subir(t, png(10, 10)).andExpect(status().isForbidden());
    }

    @Test
    void nombreYPrecioSonObligatorios() throws Exception {
        mvc.perform(con(tAdmin, post("/api/productos"), "{}")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.nombre").exists()).andExpect(jsonPath("$.campos.precio").exists());
        for (var precio : new String[]{"0", "-5", "1.005"}) {
            mvc.perform(con(tAdmin, post("/api/productos"), "{\"nombre\":\"X\",\"precio\":" + precio + "}"))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(con(tAdmin, post("/api/productos"), "{\"nombre\":\"Agua\",\"precio\":1500.50}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.imagen").doesNotExist());
    }

    @Test
    void cambiarPrecioGuardaHistorialSoloSiCambia() throws Exception {
        var url = "/api/productos/" + soda.getId();
        mvc.perform(con(tAdmin, patch(url + "/precio"), "{\"precio\":1200}")).andExpect(jsonPath("$.precio").value(1200));
        mvc.perform(con(tAdmin, patch(url + "/precio"), "{\"precio\":1200.00}")).andExpect(status().isOk());
        mvc.perform(con(tAdmin, patch(url + "/precio"), "{\"precio\":1300}")).andExpect(status().isOk());
        mvc.perform(con(tAdmin, get(url + "/precios"))).andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].anterior").value(1200)).andExpect(jsonPath("$[0].nuevo").value(1300))
                .andExpect(jsonPath("$[1].anterior").value(1000)).andExpect(jsonPath("$[1].usuario").value("Ana"))
                .andExpect(jsonPath("$[1].fecha").exists());
    }

    @Test
    void inactivoSoloLoVeElAdmin() throws Exception {
        var url = "/api/productos/" + soda.getId();
        mvc.perform(con(tAdmin, patch(url + "/estado"), "{\"activo\":false}")).andExpect(status().isOk());
        var t = token(vendedor);
        mvc.perform(con(t, get("/api/productos"))).andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(con(t, get(url))).andExpect(status().isNotFound());
        mvc.perform(con(tAdmin, get("/api/productos"))).andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void subeReemplazaYQuitaImagen() throws Exception {
        var primera = json.readTree(subir(tAdmin, png(2000, 1000)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        var urlGrande = primera.get("imagen").asString();
        assertThat(ancho(urlGrande)).isEqualTo(1200);
        assertThat(ancho(primera.get("miniatura").asString())).isEqualTo(320);

        var segunda = json.readTree(subir(tAdmin, Base64.getDecoder().decode(WEBP)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertThat(ancho(segunda.get("imagen").asString())).isEqualTo(1);
        mvc.perform(get(urlGrande)).andExpect(status().isNotFound());

        mvc.perform(con(tAdmin, delete("/api/productos/" + soda.getId() + "/imagen"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.imagen").doesNotExist());
        mvc.perform(get(segunda.get("imagen").asString())).andExpect(status().isNotFound());
    }

    @Test
    void rechazaArchivosNoValidos() throws Exception {
        subir(tAdmin, "<svg onload=alert(1)>".getBytes()).andExpect(status().isBadRequest());
        var gif = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(5, 5, BufferedImage.TYPE_INT_RGB), "gif", gif);
        subir(tAdmin, gif.toByteArray()).andExpect(status().isBadRequest());
        var cortado = java.util.Arrays.copyOf(png(300, 300), 60);
        subir(tAdmin, cortado).andExpect(status().isBadRequest());
        subir(tAdmin, new byte[5 * 1024 * 1024 + 1]).andExpect(status().isBadRequest());
        assertThat(productos.findById(soda.getId()).orElseThrow().getImagenRuta()).isNull();
    }

    @Test
    void noSirveOtrosArchivos() throws Exception {
        mvc.perform(get("/api/archivos/..%2F..%2Fpom.xml")).andExpect(status().is4xxClientError());
        mvc.perform(con(tAdmin, get("/api/archivos/pom.xml"))).andExpect(status().isNotFound());
    }

    private ResultActions subir(String token, byte[] contenido) throws Exception {
        return mvc.perform(multipart(HttpMethod.PUT, "/api/productos/" + soda.getId() + "/imagen")
                .file(new MockMultipartFile("archivo", "foto.png", "image/png", contenido))
                .header("Authorization", "Bearer " + token));
    }

    private int ancho(String url) throws Exception {
        var r = mvc.perform(get(url)).andExpect(status().isOk()).andExpect(content().contentType("image/jpeg")).andReturn();
        return ImageIO.read(new ByteArrayInputStream(r.getResponse().getContentAsByteArray())).getWidth();
    }

    private static byte[] png(int ancho, int alto) throws Exception {
        var salida = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(ancho, alto, BufferedImage.TYPE_INT_ARGB), "png", salida);
        return salida.toByteArray();
    }
}
