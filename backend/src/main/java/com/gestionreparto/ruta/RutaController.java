package com.gestionreparto.ruta;

import com.gestionreparto.comun.seguridad.UsuarioActual;
import com.gestionreparto.ruta.RutaDtos.*;
import jakarta.validation.Valid;
import java.time.LocalDate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/rutas")
public class RutaController {

    private final RutaService servicio;

    public RutaController(RutaService servicio) {
        this.servicio = servicio;
    }

    /** El vendedor ve la suya; el admin, la del vendedor que elija. */
    @GetMapping
    public RutaRespuesta ver(@RequestParam(required = false) LocalDate fecha,
                             @RequestParam(required = false) Long vendedor,
                             @AuthenticationPrincipal UsuarioActual actual) {
        return servicio.ver(fecha, vendedor, actual);
    }

    @PutMapping
    @PreAuthorize("hasRole('VENDEDOR')")
    public RutaRespuesta guardar(@Valid @RequestBody DatosRuta datos, @AuthenticationPrincipal UsuarioActual actual) {
        return servicio.guardar(datos, actual);
    }
}
