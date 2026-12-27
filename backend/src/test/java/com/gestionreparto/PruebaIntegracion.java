package com.gestionreparto;

import com.gestionreparto.usuario.Rol;
import com.gestionreparto.usuario.Usuario;
import com.gestionreparto.usuario.UsuarioRepository;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.io.IOException;
import java.io.UncheckedIOException;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.json.JsonMapper;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** Base de los tests: app completa contra un PostgreSQL real y temporal. */
@SpringBootTest
@TestPropertySource(properties = {
        "app.jwt.secreto=secreto-solo-para-tests-0123456789-abcdef",
        "app.sesion.cookie-segura=true", "app.admin.email=", "app.admin.password=", "app.negocio.nombre=Distribuidora \u00d1and\u00fa",
        "app.archivos.carpeta=target/archivos-test"})
@AutoConfigureMockMvc
public abstract class PruebaIntegracion {

    protected static final String PASSWORD = "clave-de-prueba";
    private static final EmbeddedPostgres PG = iniciar();

    @Autowired protected MockMvc mvc;
    @Autowired protected JsonMapper json;
    @Autowired protected JdbcTemplate jdbc;
    @Autowired protected UsuarioRepository usuarios;
    @Autowired protected PasswordEncoder encoder;

    protected Usuario admin;
    protected Usuario vendedor;

    @DynamicPropertySource
    static void base(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", () -> PG.getJdbcUrl("postgres", "postgres"));
        r.add("spring.datasource.username", () -> "postgres");
        r.add("spring.datasource.password", () -> "postgres");
    }

    @BeforeEach
    void datosIniciales() {
        jdbc.execute("TRUNCATE usuario, producto RESTART IDENTITY CASCADE");
        admin = crearUsuario("Ana", "ana@test.com", Rol.ADMIN);
        vendedor = crearUsuario("Beto", "beto@test.com", Rol.VENDEDOR);
    }

    protected Usuario crearUsuario(String nombre, String email, Rol rol) {
        return usuarios.save(new Usuario(nombre, email, encoder.encode(PASSWORD), rol));
    }

    protected MvcResult login(String email, String password) throws Exception {
        return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password))).andReturn();
    }

    protected String token(Usuario usuario) throws Exception {
        return tokenDe(login(usuario.getEmail(), PASSWORD));
    }

    protected String tokenDe(MvcResult r) throws Exception {
        return json.readTree(r.getResponse().getContentAsString()).get("accessToken").asString();
    }

    protected static MockHttpServletRequestBuilder con(String token, MockHttpServletRequestBuilder request) {
        return request.header("Authorization", "Bearer " + token);
    }

    protected static MockHttpServletRequestBuilder con(String token, MockHttpServletRequestBuilder request, String cuerpo) {
        return con(token, request).contentType(MediaType.APPLICATION_JSON).content(cuerpo);
    }

    private static EmbeddedPostgres iniciar() {
        try {
            return EmbeddedPostgres.start();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
