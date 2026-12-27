package com.gestionreparto.comun;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Los días del negocio se cuentan en hora local, aunque la base y el servidor estén en UTC. */
@Component
public class Fechas {

    private final ZoneId zona;

    public Fechas(@Value("${app.zona}") ZoneId zona) {
        this.zona = zona;
    }

    public ZoneId zona() {
        return zona;
    }

    public LocalDate hoy() {
        return LocalDate.now(zona);
    }

    public OffsetDateTime inicio(LocalDate dia) {
        return dia == null ? null : dia.atStartOfDay(zona).toOffsetDateTime();
    }

    /** Comienzo del día siguiente, para comparar con "menor que". */
    public OffsetDateTime fin(LocalDate dia) {
        return dia == null ? null : inicio(dia.plusDays(1));
    }
}
