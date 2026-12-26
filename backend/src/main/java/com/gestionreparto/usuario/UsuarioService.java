package com.gestionreparto.usuario;

import com.gestionreparto.auth.RefreshTokenRepository;
import com.gestionreparto.comun.errores.NegocioException;
import com.gestionreparto.comun.seguridad.UsuarioActual;
import com.gestionreparto.usuario.UsuarioDtos.*;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class UsuarioService {

    /** Cambió el rol, la contraseña o el estado: sus conexiones abiertas ya no son confiables. */
    public record AccesoModificado(Long usuarioId) {
    }

    private final UsuarioRepository usuarios;
    private final RefreshTokenRepository tokens;
    private final PasswordEncoder encoder;
    private final ApplicationEventPublisher eventos;

    public UsuarioService(UsuarioRepository usuarios, RefreshTokenRepository tokens, PasswordEncoder encoder,
                          ApplicationEventPublisher eventos) {
        this.usuarios = usuarios;
        this.tokens = tokens;
        this.encoder = encoder;
        this.eventos = eventos;
    }

    @Transactional(readOnly = true)
    public List<UsuarioRespuesta> listar() {
        return usuarios.findAllByOrderByNombre().stream().map(UsuarioRespuesta::de).toList();
    }

    @Transactional(readOnly = true)
    public List<VendedorRespuesta> vendedoresActivos() {
        return usuarios.findByRolAndActivoTrueOrderByNombre(Rol.VENDEDOR).stream()
                .map(u -> new VendedorRespuesta(u.getId(), u.getNombre())).toList();
    }

    public UsuarioRespuesta crear(CrearUsuario datos) {
        validarEmailLibre(datos.email(), null);
        var usuario = new Usuario(datos.nombre(), datos.email(), hashear(datos.password()), datos.rol());
        return UsuarioRespuesta.de(usuarios.saveAndFlush(usuario));
    }

    public UsuarioRespuesta editar(Long id, EditarUsuario datos, UsuarioActual actual) {
        var usuario = buscar(id);
        if (id.equals(actual.id()) && datos.rol() != usuario.getRol()) {
            throw NegocioException.conflicto("No podés cambiar tu propio rol");
        }
        validarEmailLibre(datos.email(), id);
        usuario.actualizar(datos.nombre(), datos.email(), datos.rol());
        if (datos.password() != null) {
            usuario.setPasswordHash(hashear(datos.password()));
            tokens.revocarTodos(id, Instant.now());
        }
        usuarios.flush();
        eventos.publishEvent(new AccesoModificado(id));
        return UsuarioRespuesta.de(usuario);
    }

    public UsuarioRespuesta cambiarEstado(Long id, boolean activo, UsuarioActual actual) {
        if (id.equals(actual.id()) && !activo) {
            throw NegocioException.conflicto("No podés desactivar tu propio usuario");
        }
        var usuario = buscar(id);
        usuario.setActivo(activo);
        eventos.publishEvent(new AccesoModificado(id));
        if (!activo) {
            tokens.revocarTodos(id, Instant.now());
        }
        return UsuarioRespuesta.de(usuario);
    }

    private Usuario buscar(Long id) {
        return usuarios.findById(id).orElseThrow(() -> NegocioException.noEncontrado("El usuario no existe"));
    }

    private void validarEmailLibre(String email, Long idPropio) {
        usuarios.findByEmail(Usuario.normalizarEmail(email))
                .filter(u -> !u.getId().equals(idPropio))
                .ifPresent(u -> {
                    throw NegocioException.conflicto("Ya existe un usuario con ese email");
                });
    }

    /** BCrypt solo admite 72 bytes, y una letra con tilde ocupa más de uno. */
    private String hashear(String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw NegocioException.invalido("La contraseña es demasiado larga");
        }
        return encoder.encode(password);
    }
}
