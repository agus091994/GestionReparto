package com.gestionreparto.venta;

import com.gestionreparto.comun.Anulacion;
import com.gestionreparto.comun.Pagina;
import com.gestionreparto.comun.seguridad.UsuarioActual;
import com.gestionreparto.venta.VentaDtos.*;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/ventas")
public class VentaController {

    private final VentaService servicio;

    public VentaController(VentaService servicio) {
        this.servicio = servicio;
    }

    /** Solo vendedores: el stock sale del vehículo de quien vende. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('VENDEDOR')")
    public Boleta vender(@Valid @RequestBody DatosVenta datos, @RequestHeader("Idempotency-Key") UUID clave,
                         @AuthenticationPrincipal UsuarioActual actual) {
        return servicio.vender(datos, clave, actual);
    }

    @GetMapping
    public Pagina<VentaResumen> listar(@RequestParam(required = false) Long vendedor,
                                       @RequestParam(required = false) LocalDate desde,
                                       @RequestParam(required = false) LocalDate hasta,
                                       @RequestParam(defaultValue = "0") int pagina,
                                       @AuthenticationPrincipal UsuarioActual actual) {
        return servicio.listar(vendedor, desde, hasta, pagina, actual);
    }

    @GetMapping("/{id}")
    public Boleta ver(@PathVariable Long id, @AuthenticationPrincipal UsuarioActual actual) {
        return servicio.ver(id, actual);
    }

    @PostMapping("/{id}/anular")
    @PreAuthorize("hasRole('ADMIN')")
    public Boleta anular(@PathVariable Long id, @Valid @RequestBody Anulacion datos,
                         @AuthenticationPrincipal UsuarioActual actual) {
        return servicio.anular(id, datos.motivo(), actual);
    }
}
