package com.gestionreparto.vehiculo;

import com.gestionreparto.comun.Pagina;
import com.gestionreparto.comun.Texto;
import com.gestionreparto.comun.errores.NegocioException;
import com.gestionreparto.comun.idempotencia.Idempotencia;
import com.gestionreparto.comun.seguridad.UsuarioActual;
import com.gestionreparto.producto.ProductoRepository;
import com.gestionreparto.usuario.Rol;
import com.gestionreparto.usuario.Usuario;
import com.gestionreparto.usuario.UsuarioRepository;
import com.gestionreparto.vehiculo.VehiculoDtos.*;
import java.util.List;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class VehiculoService {

    private static final String CONSULTA = """
            SELECT v.id, v.patente, v.descripcion, v.vendedor_id, u.nombre AS vendedor, v.activo,
                   COALESCE(SUM(s.cantidad), 0) AS unidades,
                   COUNT(*) FILTER (WHERE s.cantidad < 0) AS productos_en_negativo
            FROM vehiculo v
            LEFT JOIN usuario u ON u.id = v.vendedor_id
            LEFT JOIN stock_vehiculo s ON s.vehiculo_id = v.id
            WHERE CAST(:id AS BIGINT) IS NULL OR v.id = :id
            GROUP BY v.id, u.nombre
            ORDER BY v.activo DESC, v.patente""";

    private final VehiculoRepository vehiculos;
    private final UsuarioRepository usuarios;
    private final ProductoRepository productos;
    private final StockService stock;
    private final Idempotencia idempotencia;
    private final JdbcClient jdbc;

    public VehiculoService(VehiculoRepository vehiculos, UsuarioRepository usuarios, ProductoRepository productos,
                           StockService stock, Idempotencia idempotencia, JdbcClient jdbc) {
        this.vehiculos = vehiculos;
        this.usuarios = usuarios;
        this.productos = productos;
        this.stock = stock;
        this.idempotencia = idempotencia;
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public List<VehiculoRespuesta> listar() {
        return jdbc.sql(CONSULTA).param("id", null).query(VehiculoRespuesta.class).list();
    }

    @Transactional(readOnly = true)
    public VehiculoRespuesta ver(Long id) {
        return jdbc.sql(CONSULTA).param("id", id).query(VehiculoRespuesta.class).optional()
                .orElseThrow(VehiculoService::noExiste);
    }

    public VehiculoRespuesta crear(DatosVehiculo datos) {
        validarPatenteLibre(datos.patente(), null);
        var vehiculo = new Vehiculo(datos.patente(), datos.descripcion(), vendedorPara(datos.vendedorId(), null));
        return ver(vehiculos.saveAndFlush(vehiculo).getId());
    }

    public VehiculoRespuesta editar(Long id, DatosVehiculo datos) {
        var vehiculo = vehiculos.bloquear(id).orElseThrow(VehiculoService::noExiste);
        if (!vehiculo.isActivo()) {
            throw inactivo();
        }
        validarPatenteLibre(datos.patente(), id);
        vehiculo.actualizar(datos.patente(), datos.descripcion(), vendedorPara(datos.vendedorId(), id));
        vehiculos.flush();
        return ver(id);
    }

    public VehiculoRespuesta cambiarEstado(Long id, boolean activo) {
        var vehiculo = vehiculos.bloquear(id).orElseThrow(VehiculoService::noExiste);
        if (!activo) {
            stock.exigirVacio(id);
        }
        vehiculo.cambiarEstado(activo);
        vehiculos.flush();
        return ver(id);
    }

    public List<StockRespuesta> registrar(Long id, RegistrarMovimiento datos, UUID clave, UsuarioActual actual) {
        idempotencia.ejecutar(actual.id(), clave, "movimiento-stock:" + id, datos, () -> {
            var vehiculo = vehiculos.retener(id).orElseThrow(VehiculoService::noExiste);
            if (!vehiculo.isActivo()) {
                throw inactivo();
            }
            var resultantes = stock.mover(id, datos.tipo(), validar(datos), actual.id(), datos.motivo());
            if (datos.tipo() == TipoMovimiento.DESCARGA && resultantes.values().stream().anyMatch(c -> c < 0)) {
                throw NegocioException.conflicto(
                        "No se puede descargar más de lo que figura en el vehículo. Si el stock está mal, ajustalo primero");
            }
            return id;
        });
        return stock.stock(id);
    }

    @Transactional(readOnly = true)
    public List<StockRespuesta> stock(Long id) {
        exigirQueExista(id);
        return stock.stock(id);
    }

    @Transactional(readOnly = true)
    public Pagina<MovimientoRespuesta> movimientos(Long id, Long productoId, int pagina) {
        exigirQueExista(id);
        return stock.movimientos(id, productoId, pagina);
    }

    /** Sin vehículo asignado devuelve la patente en null. */
    @Transactional(readOnly = true)
    public MiStock miStock(UsuarioActual actual) {
        return vehiculos.findByVendedorId(actual.id())
                .map(v -> new MiStock(v.getPatente(), stock.stock(v.getId())))
                .orElseGet(() -> new MiStock(null, List.of()));
    }

    private TreeMap<Long, Integer> validar(RegistrarMovimiento datos) {
        if (datos.tipo() == TipoMovimiento.VENTA || datos.tipo() == TipoMovimiento.ANULACION) {
            throw NegocioException.invalido("Las ventas y anulaciones se registran desde Ventas");
        }
        boolean ajuste = datos.tipo() == TipoMovimiento.AJUSTE;
        if (ajuste && Texto.oNulo(datos.motivo()) == null) {
            throw NegocioException.invalido("Indicá el motivo del ajuste");
        }
        var cantidades = new TreeMap<Long, Integer>();
        int signo = datos.tipo() == TipoMovimiento.DESCARGA ? -1 : 1;
        for (var item : datos.items()) {
            if (item.cantidad() == 0 || (!ajuste && item.cantidad() < 0)) {
                throw NegocioException.invalido("Las cantidades tienen que ser mayores a cero");
            }
            if (cantidades.put(item.productoId(), signo * item.cantidad()) != null) {
                throw NegocioException.invalido("Hay un producto repetido");
            }
        }
        if (productos.findAllById(cantidades.keySet()).size() != cantidades.size()) {
            throw NegocioException.invalido("Uno de los productos no existe");
        }
        return cantidades;
    }

    private Usuario vendedorPara(Long vendedorId, Long vehiculoId) {
        if (vendedorId == null) {
            return null;
        }
        var vendedor = usuarios.findById(vendedorId)
                .filter(u -> u.isActivo() && u.getRol() == Rol.VENDEDOR)
                .orElseThrow(() -> NegocioException.invalido("El vendedor elegido no está disponible"));
        vehiculos.findByVendedorId(vendedorId).filter(v -> !v.getId().equals(vehiculoId)).ifPresent(v -> {
            throw NegocioException.conflicto(vendedor.getNombre() + " ya tiene asignado el vehículo " + v.getPatente());
        });
        return vendedor;
    }

    private void validarPatenteLibre(String patente, Long idPropio) {
        vehiculos.findByPatente(Vehiculo.normalizarPatente(patente)).filter(v -> !v.getId().equals(idPropio))
                .ifPresent(v -> {
                    throw NegocioException.conflicto("Ya existe un vehículo con esa patente");
                });
    }

    private void exigirQueExista(Long id) {
        if (!vehiculos.existsById(id)) {
            throw noExiste();
        }
    }

    private static NegocioException noExiste() {
        return NegocioException.noEncontrado("El vehículo no existe");
    }

    private static NegocioException inactivo() {
        return NegocioException.conflicto("El vehículo está inactivo");
    }
}
