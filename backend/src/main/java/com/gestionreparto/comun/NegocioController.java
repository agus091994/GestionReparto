package com.gestionreparto.comun;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class NegocioController {

    public record Negocio(String nombre) {
    }

    private final Negocio negocio;

    public NegocioController(@Value("${app.negocio.nombre}") String nombre) {
        this.negocio = new Negocio(nombre);
    }

    /** Lo que encabeza los comprobantes. */
    @GetMapping("/api/negocio")
    public Negocio negocio() {
        return negocio;
    }
}
