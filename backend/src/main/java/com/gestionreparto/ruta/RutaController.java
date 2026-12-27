package com.gestionreparto.ruta;

import com.gestionreparto.comun.seguridad.UsuarioActual;
import com.gestionreparto.ruta.RutaDtos.*;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/rutas")
public class RutaController {

    private final RutaService servicio;
    private final DiasVisitaService dias;

    public RutaController(RutaService servicio, DiasVisitaService dias) {
        this.servicio = servicio;
        this.dias = dias;
    }

    /** El vendedor ve la suya; el admin, la del vendedor que elija. */
    @GetMapping
    public RutaRespuesta ver(@RequestParam(required = false) LocalDate fecha,
                             @RequestParam(required = false) Long vendedor,
                             @AuthenticationPrincipal UsuarioActual actual) {
        return servicio.ver(fecha, vendedor, actual);
    }

    @PutMapping("/orden")
    @PreAuthorize("hasRole('VENDEDOR')")
    public RutaRespuesta ordenar(@Valid @RequestBody Orden datos, @AuthenticationPrincipal UsuarioActual actual) {
        return servicio.ordenar(datos, actual);
    }

    @PutMapping("/visitas")
    @PreAuthorize("hasRole('VENDEDOR')")
    public RutaRespuesta marcar(@Valid @RequestBody Marcar datos, @AuthenticationPrincipal UsuarioActual actual) {
        return servicio.marcar(datos, actual);
    }

    @PutMapping("/pasar")
    @PreAuthorize("hasRole('VENDEDOR')")
    public RutaRespuesta pasar(@Valid @RequestBody Pasar datos, @AuthenticationPrincipal UsuarioActual actual) {
        return servicio.pasar(datos, actual);
    }

    /** Los días fijos de cada cliente. Los cambian el vendedor, en los suyos, y el admin. */
    @GetMapping("/dias")
    public List<DiasCliente> dias(@RequestParam(required = false) Long vendedor,
                                  @RequestParam(required = false) Long cliente,
                                  @AuthenticationPrincipal UsuarioActual actual) {
        return dias.listar(vendedor, cliente, actual);
    }

    @PutMapping("/dias/{clienteId}")
    public DiasCliente guardarDias(@PathVariable Long clienteId, @Valid @RequestBody DatosDias datos,
                                   @AuthenticationPrincipal UsuarioActual actual) {
        return dias.guardar(clienteId, datos, actual);
    }
}
