package com.gestionreparto.cuenta;

import com.gestionreparto.comun.Anulacion;
import com.gestionreparto.comun.Pagina;
import com.gestionreparto.comun.seguridad.UsuarioActual;
import com.gestionreparto.cuenta.CuentaDtos.*;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class CuentaController {

    private final CuentaService servicio;

    public CuentaController(CuentaService servicio) {
        this.servicio = servicio;
    }

    @PostMapping("/pagos")
    @ResponseStatus(HttpStatus.CREATED)
    public PagoRespuesta pagar(@Valid @RequestBody DatosPago datos, @RequestHeader("Idempotency-Key") UUID clave,
                               @AuthenticationPrincipal UsuarioActual actual) {
        return servicio.pagar(datos, clave, actual);
    }

    @GetMapping("/pagos")
    public Pagina<PagoRespuesta> pagos(@RequestParam(required = false) Long vendedor,
                                       @RequestParam(required = false) LocalDate desde,
                                       @RequestParam(required = false) LocalDate hasta,
                                       @RequestParam(defaultValue = "0") int pagina,
                                       @AuthenticationPrincipal UsuarioActual actual) {
        return servicio.pagos(vendedor, desde, hasta, pagina, actual);
    }

    @GetMapping("/control-dia")
    public ControlDia control(@RequestParam(required = false) LocalDate fecha,
                              @RequestParam(required = false) Long vendedor,
                              @AuthenticationPrincipal UsuarioActual actual) {
        return servicio.control(fecha, vendedor, actual);
    }

    @PostMapping("/pagos/{id}/anular")
    @PreAuthorize("hasRole('ADMIN')")
    public PagoRespuesta anular(@PathVariable Long id, @Valid @RequestBody Anulacion datos,
                                @AuthenticationPrincipal UsuarioActual actual) {
        return servicio.anularPago(id, datos.motivo(), actual);
    }

    @GetMapping("/clientes/{id}/cuenta")
    public Pagina<MovimientoCuenta> cuenta(@PathVariable Long id, @RequestParam(defaultValue = "0") int pagina,
                                           @AuthenticationPrincipal UsuarioActual actual) {
        return servicio.cuenta(id, pagina, actual);
    }

    @GetMapping("/clientes/{id}/historial")
    public Pagina<Historial> historial(@PathVariable Long id, @RequestParam(defaultValue = "0") int pagina,
                                       @AuthenticationPrincipal UsuarioActual actual) {
        return servicio.historial(id, pagina, actual);
    }

    @GetMapping("/deudores")
    public Deudores deudores(@RequestParam(required = false) Long vendedor, @AuthenticationPrincipal UsuarioActual actual) {
        return servicio.deudores(vendedor, actual);
    }
}
