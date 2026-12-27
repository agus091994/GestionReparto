package com.gestionreparto.alerta;

import com.gestionreparto.alerta.AlertaDtos.*;
import com.gestionreparto.comun.Pagina;
import com.gestionreparto.comun.seguridad.UsuarioActual;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/alertas")
@PreAuthorize("hasRole('ADMIN')")
public class AlertaController {

    private final AlertaService servicio;

    public AlertaController(AlertaService servicio) {
        this.servicio = servicio;
    }

    @GetMapping
    public Pagina<AlertaRespuesta> listar(@RequestParam(defaultValue = "PENDIENTE") Estado estado,
                                          @RequestParam(defaultValue = "0") int pagina) {
        return servicio.listar(estado, pagina);
    }

    @GetMapping("/pendientes")
    public Pendientes pendientes() {
        return servicio.pendientes();
    }

    @GetMapping("/reporte")
    public List<Diferencia> reporte(@RequestParam(required = false) Long vendedor,
                                    @RequestParam(required = false) LocalDate desde,
                                    @RequestParam(required = false) LocalDate hasta) {
        return servicio.reporte(vendedor, desde, hasta);
    }

    @GetMapping("/{id}")
    public AlertaRespuesta ver(@PathVariable Long id) {
        return servicio.ver(id);
    }

    @PostMapping("/{id}/resolver")
    public AlertaRespuesta resolver(@PathVariable Long id, @Valid @RequestBody Resolver datos,
                                    @RequestHeader("Idempotency-Key") UUID clave,
                                    @AuthenticationPrincipal UsuarioActual actual) {
        return servicio.resolver(id, datos, clave, actual);
    }
}
