package com.gestionreparto.comun.seguridad;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("app.jwt")
public record JwtPropiedades(@NotNull @Size(min = 32) String secreto, @NotNull Duration duracion) {

    @Override
    public String toString() {
        return "JwtPropiedades[duracion=" + duracion + "]";
    }
}
