package com.gestionreparto.comun.archivos;

import com.gestionreparto.comun.errores.NegocioException;
import java.time.Duration;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/archivos")
public class ArchivoController {

    private final AlmacenArchivos almacen;

    public ArchivoController(AlmacenArchivos almacen) {
        this.almacen = almacen;
    }

    /** El patrón de la ruta impide pedir cualquier otro archivo del disco. */
    @GetMapping("/{nombre:[0-9a-f-]{36}(?:-min)?\\.jpg}")
    public ResponseEntity<byte[]> ver(@PathVariable String nombre) {
        var contenido = almacen.leer(nombre).orElseThrow(() -> NegocioException.noEncontrado("La imagen no existe"));
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_JPEG)
                .cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable())
                .body(contenido);
    }
}
