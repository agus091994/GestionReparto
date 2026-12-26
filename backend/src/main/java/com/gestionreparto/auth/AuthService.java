package com.gestionreparto.auth;

import com.gestionreparto.comun.errores.NegocioException;
import com.gestionreparto.comun.seguridad.JwtPropiedades;
import com.gestionreparto.usuario.Usuario;
import com.gestionreparto.usuario.UsuarioDtos.UsuarioRespuesta;
import com.gestionreparto.usuario.UsuarioRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    /** Margen para dos pestañas que renuevan a la vez o una respuesta perdida por mala conexión. */
    private static final Duration GRACIA_ROTACION = Duration.ofSeconds(30);

    public record Sesion(String accessToken, UsuarioRespuesta usuario, String refreshToken) {
    }

    private final UsuarioRepository usuarios;
    private final RefreshTokenRepository tokens;
    private final PasswordEncoder encoder;
    private final JwtEncoder jwtEncoder;
    private final JwtPropiedades jwt;
    private final LimiteIntentos limite;
    private final Duration duracionSesion;
    private final String hashFicticio;
    private final SecureRandom azar = new SecureRandom();

    public AuthService(UsuarioRepository usuarios, RefreshTokenRepository tokens, PasswordEncoder encoder,
                       JwtEncoder jwtEncoder, JwtPropiedades jwt, LimiteIntentos limite,
                       @Value("${app.sesion.duracion}") Duration duracionSesion) {
        this.usuarios = usuarios;
        this.tokens = tokens;
        this.encoder = encoder;
        this.jwtEncoder = jwtEncoder;
        this.jwt = jwt;
        this.limite = limite;
        this.duracionSesion = duracionSesion;
        this.hashFicticio = encoder.encode("ficticia");
    }

    @Transactional
    public Sesion login(String email, String password, String ip) {
        var normalizado = Usuario.normalizarEmail(email);
        var clave = normalizado + "|" + ip;
        limite.verificar(clave);
        var usuario = usuarios.findByEmail(normalizado).orElse(null);
        // Compara siempre, para que el tiempo de respuesta no revele qué emails existen
        var coincide = encoder.matches(password, usuario == null ? hashFicticio : usuario.getPasswordHash());
        if (usuario == null || !coincide || !usuario.isActivo()) {
            limite.registrarFallo(clave);
            throw NegocioException.noAutenticado("Email o contraseña incorrectos");
        }
        limite.limpiar(clave);
        tokens.borrarVencidos(usuario.getId(), Instant.now());
        return abrirSesion(usuario);
    }

    /** La revocación por reuso debe quedar guardada aunque la respuesta sea un error. */
    @Transactional(noRollbackFor = NegocioException.class)
    public Sesion renovar(String refreshToken) {
        var ahora = Instant.now();
        var token = refreshToken == null ? null : tokens.findByTokenHash(hash(refreshToken)).orElse(null);
        if (token == null || token.getRevocadoEn() != null || token.getVenceEn().isBefore(ahora)
                || !token.getUsuario().isActivo()) {
            throw sesionVencida();
        }
        if (token.getRotadoEn() == null) {
            token.rotar(ahora);
        } else if (token.getRotadoEn().plus(GRACIA_ROTACION).isBefore(ahora)) {
            // Un token ya usado que reaparece pudo ser robado: se cierran todas las sesiones
            tokens.revocarTodos(token.getUsuario().getId(), ahora);
            throw sesionVencida();
        }
        return abrirSesion(token.getUsuario());
    }

    @Transactional
    public void cerrar(String refreshToken) {
        if (refreshToken != null) {
            tokens.findByTokenHash(hash(refreshToken)).ifPresent(t -> t.revocar(Instant.now()));
        }
    }

    private Sesion abrirSesion(Usuario usuario) {
        var ahora = Instant.now();
        var bytes = new byte[32];
        azar.nextBytes(bytes);
        var refresh = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        tokens.save(new RefreshToken(usuario, hash(refresh), ahora.plus(duracionSesion)));

        var claims = JwtClaimsSet.builder()
                .subject(usuario.getId().toString())
                .issuedAt(ahora)
                .expiresAt(ahora.plus(jwt.duracion()))
                .build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        var access = jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new Sesion(access, UsuarioRespuesta.de(usuario), refresh);
    }

    private static NegocioException sesionVencida() {
        return NegocioException.noAutenticado("Tu sesión venció. Volvé a ingresar");
    }

    static String hash(String token) {
        try {
            var digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
