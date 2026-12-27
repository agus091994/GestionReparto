package com.gestionreparto.pedido;

import com.gestionreparto.comun.Pagina;
import com.gestionreparto.comun.seguridad.UsuarioActual;
import com.gestionreparto.pedido.PedidoDtos.*;
import com.gestionreparto.venta.VentaDtos.Boleta;
import com.gestionreparto.venta.VentaDtos.Cobro;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/pedidos")
public class PedidoController {

    private final PedidoService servicio;

    public PedidoController(PedidoService servicio) {
        this.servicio = servicio;
    }

    @GetMapping
    public Pagina<PedidoResumen> listar(@RequestParam(required = false) Long vendedor,
                                        @RequestParam(required = false) EstadoPedido estado,
                                        @RequestParam(required = false) LocalDate desde,
                                        @RequestParam(required = false) LocalDate hasta,
                                        @RequestParam(defaultValue = "0") int pagina,
                                        @AuthenticationPrincipal UsuarioActual actual) {
        return servicio.listar(vendedor, estado, desde, hasta, pagina, actual);
    }

    @GetMapping("/{id}")
    public PedidoRespuesta ver(@PathVariable Long id, @AuthenticationPrincipal UsuarioActual actual) {
        return servicio.ver(id, actual);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PedidoRespuesta crear(@Valid @RequestBody CrearPedido datos, @RequestHeader("Idempotency-Key") UUID clave,
                                 @AuthenticationPrincipal UsuarioActual actual) {
        return servicio.crear(datos, clave, actual);
    }

    @PutMapping("/{id}")
    public PedidoRespuesta editar(@PathVariable Long id, @Valid @RequestBody EditarPedido datos,
                                  @AuthenticationPrincipal UsuarioActual actual) {
        return servicio.editar(id, datos, actual);
    }

    @PostMapping("/{id}/cancelar")
    public PedidoRespuesta cancelar(@PathVariable Long id, @AuthenticationPrincipal UsuarioActual actual) {
        return servicio.cancelar(id, actual);
    }

    @PostMapping("/{id}/entregar")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('VENDEDOR')")
    public Boleta entregar(@PathVariable Long id, @Valid @RequestBody Cobro cobro,
                           @RequestHeader("Idempotency-Key") UUID clave, @AuthenticationPrincipal UsuarioActual actual) {
        return servicio.entregar(id, cobro, clave, actual);
    }
}
