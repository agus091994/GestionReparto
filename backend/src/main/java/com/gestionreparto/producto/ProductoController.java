package com.gestionreparto.producto;

import com.gestionreparto.comun.CambiarEstado;
import com.gestionreparto.comun.seguridad.UsuarioActual;
import com.gestionreparto.producto.ProductoDtos.*;
import jakarta.validation.Valid;
import java.io.IOException;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/productos")
public class ProductoController {

    private static final String SOLO_ADMIN = "hasRole('ADMIN')";

    private final ProductoService servicio;

    public ProductoController(ProductoService servicio) {
        this.servicio = servicio;
    }

    @GetMapping
    public List<ProductoRespuesta> listar(@AuthenticationPrincipal UsuarioActual actual) {
        return servicio.listar(actual);
    }

    @GetMapping("/{id}")
    public ProductoRespuesta ver(@PathVariable Long id, @AuthenticationPrincipal UsuarioActual actual) {
        return servicio.ver(id, actual);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(SOLO_ADMIN)
    public ProductoRespuesta crear(@Valid @RequestBody CrearProducto datos) {
        return servicio.crear(datos);
    }

    @PutMapping("/{id}")
    @PreAuthorize(SOLO_ADMIN)
    public ProductoRespuesta editar(@PathVariable Long id, @Valid @RequestBody EditarProducto datos) {
        return servicio.editar(id, datos);
    }

    @PatchMapping("/{id}/precio")
    @PreAuthorize(SOLO_ADMIN)
    public ProductoRespuesta cambiarPrecio(@PathVariable Long id, @Valid @RequestBody CambiarPrecio datos,
                                           @AuthenticationPrincipal UsuarioActual actual) {
        return servicio.cambiarPrecio(id, datos.precio(), actual);
    }

    @PatchMapping("/{id}/estado")
    @PreAuthorize(SOLO_ADMIN)
    public ProductoRespuesta cambiarEstado(@PathVariable Long id, @Valid @RequestBody CambiarEstado datos) {
        return servicio.cambiarEstado(id, datos.activo());
    }

    @GetMapping("/{id}/precios")
    @PreAuthorize(SOLO_ADMIN)
    public List<PrecioRespuesta> precios(@PathVariable Long id) {
        return servicio.precios(id);
    }

    @PutMapping("/{id}/imagen")
    @PreAuthorize(SOLO_ADMIN)
    public ProductoRespuesta cambiarImagen(@PathVariable Long id, @RequestParam MultipartFile archivo) throws IOException {
        return servicio.cambiarImagen(id, archivo.getBytes());
    }

    @DeleteMapping("/{id}/imagen")
    @PreAuthorize(SOLO_ADMIN)
    public ProductoRespuesta quitarImagen(@PathVariable Long id) {
        return servicio.quitarImagen(id);
    }
}
