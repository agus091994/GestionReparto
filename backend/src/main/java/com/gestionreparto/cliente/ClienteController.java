package com.gestionreparto.cliente;

import com.gestionreparto.cliente.ClienteDtos.*;
import com.gestionreparto.comun.Pagina;
import com.gestionreparto.comun.seguridad.UsuarioActual;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/clientes")
public class ClienteController {

    private final ClienteService servicio;

    public ClienteController(ClienteService servicio) {
        this.servicio = servicio;
    }

    @GetMapping
    public Pagina<ClienteRespuesta> listar(@RequestParam(required = false) String buscar,
                                           @RequestParam(defaultValue = "false") boolean conDeuda,
                                           @RequestParam(defaultValue = "false") boolean inactivos,
                                           @RequestParam(required = false) Long vendedor,
                                           @RequestParam(defaultValue = "0") int pagina,
                                           @AuthenticationPrincipal UsuarioActual actual) {
        return servicio.listar(buscar, conDeuda, inactivos, vendedor, pagina, actual);
    }

    @GetMapping("/{id}")
    public ClienteRespuesta ver(@PathVariable Long id, @AuthenticationPrincipal UsuarioActual actual) {
        return servicio.ver(id, actual);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ClienteRespuesta crear(@Valid @RequestBody DatosCliente datos, @AuthenticationPrincipal UsuarioActual actual) {
        return servicio.crear(datos, actual);
    }

    @PutMapping("/{id}")
    public ClienteRespuesta editar(@PathVariable Long id, @Valid @RequestBody DatosCliente datos,
                                   @AuthenticationPrincipal UsuarioActual actual) {
        return servicio.editar(id, datos, actual);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void darDeBaja(@PathVariable Long id, @AuthenticationPrincipal UsuarioActual actual) {
        servicio.darDeBaja(id, actual);
    }

    @PostMapping("/{id}/reactivar")
    @PreAuthorize("hasRole('ADMIN')")
    public ClienteRespuesta reactivar(@PathVariable Long id, @AuthenticationPrincipal UsuarioActual actual) {
        return servicio.reactivar(id, actual);
    }
}
