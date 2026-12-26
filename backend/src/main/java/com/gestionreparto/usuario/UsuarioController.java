package com.gestionreparto.usuario;

import com.gestionreparto.comun.CambiarEstado;
import com.gestionreparto.comun.seguridad.UsuarioActual;
import com.gestionreparto.usuario.UsuarioDtos.*;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class UsuarioController {

    private final UsuarioService servicio;

    public UsuarioController(UsuarioService servicio) {
        this.servicio = servicio;
    }

    /** Lo usa cualquier usuario, por ejemplo para elegir a quién transferir un cliente. */
    @GetMapping("/vendedores")
    public List<VendedorRespuesta> vendedores() {
        return servicio.vendedoresActivos();
    }

    @GetMapping("/usuarios")
    @PreAuthorize("hasRole('ADMIN')")
    public List<UsuarioRespuesta> listar() {
        return servicio.listar();
    }

    @PostMapping("/usuarios")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public UsuarioRespuesta crear(@Valid @RequestBody CrearUsuario datos) {
        return servicio.crear(datos);
    }

    @PutMapping("/usuarios/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public UsuarioRespuesta editar(@PathVariable Long id, @Valid @RequestBody EditarUsuario datos,
                                   @AuthenticationPrincipal UsuarioActual actual) {
        return servicio.editar(id, datos, actual);
    }

    @PatchMapping("/usuarios/{id}/estado")
    @PreAuthorize("hasRole('ADMIN')")
    public UsuarioRespuesta cambiarEstado(@PathVariable Long id, @Valid @RequestBody CambiarEstado datos,
                                          @AuthenticationPrincipal UsuarioActual actual) {
        return servicio.cambiarEstado(id, datos.activo(), actual);
    }
}
