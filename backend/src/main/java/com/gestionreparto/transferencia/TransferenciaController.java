package com.gestionreparto.transferencia;

import com.gestionreparto.comun.Pagina;
import com.gestionreparto.comun.seguridad.UsuarioActual;
import com.gestionreparto.transferencia.TransferenciaDtos.*;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/transferencias")
public class TransferenciaController {

    private final TransferenciaService servicio;

    public TransferenciaController(TransferenciaService servicio) {
        this.servicio = servicio;
    }

    @GetMapping
    public Pagina<TransferenciaRespuesta> listar(@RequestParam(required = false) Long cliente,
                                                 @RequestParam(defaultValue = "0") int pagina,
                                                 @AuthenticationPrincipal UsuarioActual actual) {
        return servicio.listar(cliente, pagina, actual);
    }

    @GetMapping("/avisos")
    public Avisos avisos(@AuthenticationPrincipal UsuarioActual actual) {
        return servicio.avisos(actual);
    }

    @PostMapping("/vistas")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('ADMIN')")
    public void marcarVistas() {
        servicio.marcarVistas();
    }

    @PostMapping("/directa")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('ADMIN')")
    public void transferir(@Valid @RequestBody Directa datos, @RequestHeader("Idempotency-Key") UUID clave,
                           @AuthenticationPrincipal UsuarioActual actual) {
        servicio.transferir(datos, clave, actual);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('VENDEDOR')")
    public TransferenciaRespuesta solicitar(@Valid @RequestBody Solicitud datos,
                                            @RequestHeader("Idempotency-Key") UUID clave,
                                            @AuthenticationPrincipal UsuarioActual actual) {
        return servicio.solicitar(datos, clave, actual);
    }

    @PostMapping("/{id}/aceptar")
    @PreAuthorize("hasRole('VENDEDOR')")
    public TransferenciaRespuesta aceptar(@PathVariable Long id, @AuthenticationPrincipal UsuarioActual actual) {
        return servicio.aceptar(id, actual);
    }

    @PostMapping("/{id}/rechazar")
    @PreAuthorize("hasRole('VENDEDOR')")
    public TransferenciaRespuesta rechazar(@PathVariable Long id, @AuthenticationPrincipal UsuarioActual actual) {
        return servicio.rechazar(id, actual);
    }

    @PostMapping("/{id}/cancelar")
    public TransferenciaRespuesta cancelar(@PathVariable Long id, @AuthenticationPrincipal UsuarioActual actual) {
        return servicio.cancelar(id, actual);
    }
}
