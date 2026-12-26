package com.gestionreparto.comun.seguridad;

import com.gestionreparto.usuario.Usuario;
import com.gestionreparto.usuario.UsuarioRepository;
import java.util.List;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.stereotype.Component;

/** Lee el usuario en cada request: una baja o un cambio de rol se aplican al instante. */
@Component
public class AutenticadorJwt {

    private final UsuarioRepository usuarios;

    public AutenticadorJwt(UsuarioRepository usuarios) {
        this.usuarios = usuarios;
    }

    public AbstractAuthenticationToken autenticar(Jwt jwt) {
        var usuario = usuarios.findById(Long.valueOf(jwt.getSubject()))
                .filter(Usuario::isActivo)
                .orElseThrow(() -> new InvalidBearerTokenException("Usuario inactivo"));
        var actual = new UsuarioActual(usuario.getId(), usuario.getNombre(), usuario.getRol());
        return new UsernamePasswordAuthenticationToken(actual, jwt,
                List.of(new SimpleGrantedAuthority("ROLE_" + usuario.getRol())));
    }
}
