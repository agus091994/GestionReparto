package com.gestionreparto.vehiculo;

import com.gestionreparto.comun.CambiarEstado;
import com.gestionreparto.comun.Pagina;
import com.gestionreparto.comun.seguridad.UsuarioActual;
import com.gestionreparto.vehiculo.VehiculoDtos.*;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/vehiculos")
@PreAuthorize("hasRole('ADMIN')")
public class VehiculoController {

    private final VehiculoService servicio;

    public VehiculoController(VehiculoService servicio) {
        this.servicio = servicio;
    }

    @GetMapping
    public List<VehiculoRespuesta> listar() {
        return servicio.listar();
    }

    @GetMapping("/{id}")
    public VehiculoRespuesta ver(@PathVariable Long id) {
        return servicio.ver(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public VehiculoRespuesta crear(@Valid @RequestBody DatosVehiculo datos) {
        return servicio.crear(datos);
    }

    @PutMapping("/{id}")
    public VehiculoRespuesta editar(@PathVariable Long id, @Valid @RequestBody DatosVehiculo datos) {
        return servicio.editar(id, datos);
    }

    @PatchMapping("/{id}/estado")
    public VehiculoRespuesta cambiarEstado(@PathVariable Long id, @Valid @RequestBody CambiarEstado datos) {
        return servicio.cambiarEstado(id, datos.activo());
    }

    @GetMapping("/{id}/stock")
    public List<StockRespuesta> stock(@PathVariable Long id) {
        return servicio.stock(id);
    }

    @GetMapping("/{id}/movimientos")
    public Pagina<MovimientoRespuesta> movimientos(@PathVariable Long id, @RequestParam(required = false) Long producto,
                                                   @RequestParam(defaultValue = "0") int pagina) {
        return servicio.movimientos(id, producto, pagina);
    }

    @PostMapping("/{id}/movimientos")
    public List<StockRespuesta> registrar(@PathVariable Long id, @Valid @RequestBody RegistrarMovimiento datos,
                                          @RequestHeader("Idempotency-Key") UUID clave,
                                          @AuthenticationPrincipal UsuarioActual actual) {
        return servicio.registrar(id, datos, clave, actual);
    }
}
