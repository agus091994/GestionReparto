package com.gestionreparto.cliente;

import com.gestionreparto.cliente.ClienteDtos.*;
import com.gestionreparto.comun.Fechas;
import com.gestionreparto.comun.Pagina;
import com.gestionreparto.comun.Texto;
import com.gestionreparto.comun.errores.NegocioException;
import com.gestionreparto.comun.seguridad.UsuarioActual;
import com.gestionreparto.usuario.Usuario;
import com.gestionreparto.usuario.UsuarioRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class ClienteService {

    private static final int POR_PAGINA = 50;

    private final ClienteRepository clientes;
    private final UsuarioRepository usuarios;
    private final Fechas fechas;

    public ClienteService(ClienteRepository clientes, UsuarioRepository usuarios, Fechas fechas) {
        this.fechas = fechas;
        this.clientes = clientes;
        this.usuarios = usuarios;
    }

    @Transactional(readOnly = true)
    public Pagina<ClienteRespuesta> listar(String buscar, boolean conDeuda, boolean inactivos, Long vendedorId,
                                           int pagina, UsuarioActual actual) {
        var filtroVendedor = actual.esAdmin() ? vendedorId : actual.id();
        var verInactivos = actual.esAdmin() && inactivos;
        var resultado = clientes.buscar(patron(buscar), conDeuda, !verInactivos, filtroVendedor,
                PageRequest.of(Math.max(pagina, 0), POR_PAGINA));
        return Pagina.de(resultado, ClienteRespuesta::de);
    }

    @Transactional(readOnly = true)
    public ClienteRespuesta ver(Long id, UsuarioActual actual) {
        return ClienteRespuesta.de(buscarVisible(id, actual));
    }

    public ClienteRespuesta crear(DatosCliente datos, UsuarioActual actual) {
        var cliente = new Cliente(vendedorPara(datos, actual));
        aplicar(cliente, datos);
        clientes.save(cliente);
        if (datos.dias() != null) {
            datos.dias().forEach(dia -> clientes.agregarDiaDeVisita(cliente.getId(), dia, fechas.hoy()));
        }
        return ClienteRespuesta.de(cliente);
    }

    public ClienteRespuesta editar(Long id, DatosCliente datos, UsuarioActual actual) {
        var cliente = buscarVisible(id, actual);
        exigirActivo(cliente);
        aplicar(cliente, datos);
        return ClienteRespuesta.de(cliente);
    }

    public void darDeBaja(Long id, UsuarioActual actual) {
        clientes.bloquear(id);
        var cliente = buscarVisible(id, actual);
        if (cliente.getSaldo().signum() != 0) {
            throw NegocioException.conflicto("No se puede dar de baja: el cliente tiene saldo pendiente");
        }
        if (clientes.tienePedidosPendientes(id)) {
            throw NegocioException.conflicto("No se puede dar de baja: el cliente tiene pedidos pendientes");
        }
        if (clientes.tieneTransferenciaPendiente(id)) {
            throw NegocioException.conflicto("No se puede dar de baja: el cliente tiene una transferencia esperando respuesta");
        }
        cliente.setActivo(false);
    }

    public ClienteRespuesta reactivar(Long id, UsuarioActual actual) {
        var cliente = buscarVisible(id, actual);
        if (!cliente.isActivo()) {
            clientes.reiniciarDiasDeVisita(id, fechas.hoy());
        }
        cliente.setActivo(true);
        return ClienteRespuesta.de(cliente);
    }

    /** Un cliente ajeno da "no existe": no se revela que otro vendedor lo tiene. */
    public Cliente buscarVisible(Long id, UsuarioActual actual) {
        return clientes.buscarConVendedor(id)
                .filter(c -> actual.esAdmin() || (c.isActivo() && c.getVendedor().getId().equals(actual.id())))
                .orElseThrow(() -> NegocioException.noEncontrado("El cliente no existe"));
    }

    /** Bloquea al cliente para operar con su saldo o sus pedidos. */
    @Transactional(propagation = Propagation.MANDATORY)
    public Cliente bloquearParaOperar(Long id, UsuarioActual actual) {
        clientes.bloquear(id);
        var cliente = buscarVisible(id, actual);
        exigirActivo(cliente);
        return cliente;
    }

    private static void exigirActivo(Cliente cliente) {
        if (!cliente.isActivo()) {
            throw NegocioException.conflicto("El cliente está dado de baja");
        }
    }

    private Usuario vendedorPara(DatosCliente datos, UsuarioActual actual) {
        if (!actual.esAdmin()) {
            return usuarios.getReferenceById(actual.id());
        }
        if (datos.vendedorId() == null) {
            throw NegocioException.invalido("Elegí el vendedor asignado");
        }
        return usuarios.vendedorActivo(datos.vendedorId())
                .orElseThrow(() -> NegocioException.invalido("El vendedor elegido no está disponible"));
    }

    private static void aplicar(Cliente cliente, DatosCliente datos) {
        if ((datos.latitud() == null) != (datos.longitud() == null)) {
            throw NegocioException.invalido("La ubicación necesita latitud y longitud");
        }
        cliente.actualizar(datos.nombre(), Telefono.normalizar(datos.telefono()), datos.direccion(),
                coordenada(datos.latitud()), coordenada(datos.longitud()), datos.notas());
    }

    private static BigDecimal coordenada(BigDecimal valor) {
        return valor == null ? null : valor.setScale(6, RoundingMode.HALF_UP);
    }

    private static String patron(String buscar) {
        var texto = buscar == null ? "" : Texto.normalizar(buscar);
        // Un teléfono se busca aunque lo escriban con espacios o guiones
        if (texto.matches("[\\d\\s().+-]*\\d[\\d\\s().+-]*") && texto.replaceAll("\\D", "").length() >= 6) {
            texto = texto.replaceAll("\\D", "");
        }
        return Texto.patron(texto);
    }
}
