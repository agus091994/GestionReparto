package com.gestionreparto.vehiculo;

import com.gestionreparto.comun.seguridad.UsuarioActual;
import com.gestionreparto.vehiculo.VehiculoDtos.MiStock;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class MiVehiculoController {

    private final VehiculoService servicio;

    public MiVehiculoController(VehiculoService servicio) {
        this.servicio = servicio;
    }

    @GetMapping("/api/mi-vehiculo/stock")
    @PreAuthorize("hasRole('VENDEDOR')")
    public MiStock miStock(@AuthenticationPrincipal UsuarioActual actual) {
        return servicio.miStock(actual);
    }
}
