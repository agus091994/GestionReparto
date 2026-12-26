package com.gestionreparto.producto;

import com.gestionreparto.comun.archivos.AlmacenArchivos;
import com.gestionreparto.comun.archivos.ProcesadorImagen;
import com.gestionreparto.comun.errores.NegocioException;
import com.gestionreparto.comun.seguridad.UsuarioActual;
import com.gestionreparto.producto.ProductoDtos.*;
import com.gestionreparto.usuario.UsuarioRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class ProductoService {

    private static final Logger log = LoggerFactory.getLogger(ProductoService.class);

    private final ProductoRepository productos;
    private final HistorialPrecioRepository historial;
    private final UsuarioRepository usuarios;
    private final AlmacenArchivos almacen;
    private final ProcesadorImagen procesador;
    private final TransactionTemplate transaccion;

    public ProductoService(ProductoRepository productos, HistorialPrecioRepository historial, UsuarioRepository usuarios,
                           AlmacenArchivos almacen, ProcesadorImagen procesador, TransactionTemplate transaccion) {
        this.productos = productos;
        this.historial = historial;
        this.usuarios = usuarios;
        this.almacen = almacen;
        this.procesador = procesador;
        this.transaccion = transaccion;
    }

    @Transactional(readOnly = true)
    public List<ProductoRespuesta> listar(UsuarioActual actual) {
        return productos.listar(actual.esAdmin()).stream().map(ProductoRespuesta::de).toList();
    }

    @Transactional(readOnly = true)
    public ProductoRespuesta ver(Long id, UsuarioActual actual) {
        var producto = productos.findById(id).filter(p -> p.isActivo() || actual.esAdmin())
                .orElseThrow(ProductoService::noExiste);
        return ProductoRespuesta.de(producto);
    }

    @Transactional
    public ProductoRespuesta crear(CrearProducto datos) {
        return ProductoRespuesta.de(productos.save(new Producto(datos.nombre(), datos.descripcion(), datos.precio())));
    }

    @Transactional
    public ProductoRespuesta editar(Long id, EditarProducto datos) {
        var producto = productos.findById(id).orElseThrow(ProductoService::noExiste);
        producto.actualizar(datos.nombre(), datos.descripcion());
        return ProductoRespuesta.de(producto);
    }

    /** Bloquea el producto para que dos cambios simultáneos dejen bien el precio anterior. */
    @Transactional
    public ProductoRespuesta cambiarPrecio(Long id, BigDecimal nuevo, UsuarioActual actual) {
        var producto = productos.bloquear(id).orElseThrow(ProductoService::noExiste);
        var anterior = producto.getPrecio();
        if (anterior.compareTo(nuevo) != 0) {
            producto.setPrecio(nuevo);
            historial.save(new HistorialPrecio(producto, anterior, nuevo, usuarios.getReferenceById(actual.id())));
        }
        return ProductoRespuesta.de(producto);
    }

    @Transactional
    public ProductoRespuesta cambiarEstado(Long id, boolean activo) {
        var producto = productos.findById(id).orElseThrow(ProductoService::noExiste);
        producto.setActivo(activo);
        return ProductoRespuesta.de(producto);
    }

    @Transactional(readOnly = true)
    public List<PrecioRespuesta> precios(Long id) {
        if (!productos.existsById(id)) {
            throw noExiste();
        }
        return historial.delProducto(id).stream().map(PrecioRespuesta::de).toList();
    }

    /** Sin transacción abierta mientras se procesa y sube la imagen. */
    public ProductoRespuesta cambiarImagen(Long id, byte[] original) {
        if (!productos.existsById(id)) {
            throw noExiste();
        }
        var imagen = procesador.procesar(original);
        var base = UUID.randomUUID().toString();
        var grande = base + ".jpg";
        var miniatura = base + "-min.jpg";
        try {
            almacen.guardar(grande, imagen.grande());
            almacen.guardar(miniatura, imagen.miniatura());
            return reemplazarImagen(id, grande, miniatura);
        } catch (RuntimeException e) {
            borrar(grande, miniatura);
            throw e;
        }
    }

    public ProductoRespuesta quitarImagen(Long id) {
        return reemplazarImagen(id, null, null);
    }

    private ProductoRespuesta reemplazarImagen(Long id, String grande, String miniatura) {
        record Cambio(ProductoRespuesta respuesta, String grandeVieja, String miniaturaVieja) {
        }
        var cambio = transaccion.execute(t -> {
            var producto = productos.bloquear(id).orElseThrow(ProductoService::noExiste);
            var grandeVieja = producto.getImagenRuta();
            var miniaturaVieja = producto.getMiniaturaRuta();
            producto.setImagen(grande, miniatura);
            return new Cambio(ProductoRespuesta.de(producto), grandeVieja, miniaturaVieja);
        });
        borrar(cambio.grandeVieja(), cambio.miniaturaVieja());
        return cambio.respuesta();
    }

    /** Un archivo huérfano no es grave: se registra y no se corta la operación. */
    private void borrar(String... nombres) {
        for (var nombre : nombres) {
            if (nombre != null) {
                try {
                    almacen.borrar(nombre);
                } catch (RuntimeException e) {
                    log.warn("No se pudo borrar el archivo {}", nombre, e);
                }
            }
        }
    }

    private static NegocioException noExiste() {
        return NegocioException.noEncontrado("El producto no existe");
    }
}
