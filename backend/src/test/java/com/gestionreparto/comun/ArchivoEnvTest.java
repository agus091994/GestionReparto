package com.gestionreparto.comun;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;

class ArchivoEnvTest {

    @Configuration
    static class Vacia {
    }

    /** Usa la misma forma de importar que application.properties, apuntada a un .env de prueba. */
    @Test
    void elEnvSeLeeEnUtf8(@TempDir Path carpeta) throws Exception {
        var propiedades = new Properties();
        try (var entrada = Files.newInputStream(Path.of("src/main/resources/application.properties"))) {
            propiedades.load(entrada);
        }
        Files.writeString(carpeta.resolve(".env"), "NEGOCIO_NOMBRE=Distribuidora Ñandú\n");
        var importar = propiedades.getProperty("spring.config.import").split(",")[0]
                .replace("../.env", carpeta.toUri().getPath() + ".env");
        try (var contexto = new SpringApplicationBuilder(Vacia.class).web(WebApplicationType.NONE)
                .run("--spring.config.location=optional:classpath:/no-existe/", "--spring.config.import=" + importar)) {
            assertThat(contexto.getEnvironment().getProperty("NEGOCIO_NOMBRE")).isEqualTo("Distribuidora Ñandú");
        }
    }
}
