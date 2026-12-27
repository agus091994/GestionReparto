package com.gestionreparto.panel;

import com.gestionreparto.comun.seguridad.UsuarioActual;
import com.gestionreparto.panel.PanelDtos.Panel;
import java.time.LocalDate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/panel")
@PreAuthorize("hasRole('ADMIN')")
public class PanelController {

    private final PanelService servicio;

    public PanelController(PanelService servicio) {
        this.servicio = servicio;
    }

    @GetMapping
    public Panel ver(@RequestParam(required = false) LocalDate fecha, @RequestParam(required = false) Long vendedor,
                     @AuthenticationPrincipal UsuarioActual actual) {
        return servicio.ver(fecha, vendedor, actual);
    }
}
