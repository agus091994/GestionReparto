package com.gestionreparto.auth;

import com.gestionreparto.auth.AuthService.Sesion;
import com.gestionreparto.comun.seguridad.UsuarioActual;
import com.gestionreparto.usuario.UsuarioDtos.UsuarioRespuesta;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    static final String COOKIE = "refresh_token";

    public record Login(@NotBlank String email, @NotBlank String password) {
    }

    public record SesionRespuesta(String accessToken, UsuarioRespuesta usuario) {
    }

    private final AuthService servicio;
    private final Duration duracionSesion;
    private final boolean cookieSegura;

    public AuthController(AuthService servicio, @Value("${app.sesion.duracion}") Duration duracionSesion,
                          @Value("${app.sesion.cookie-segura}") boolean cookieSegura) {
        this.servicio = servicio;
        this.duracionSesion = duracionSesion;
        this.cookieSegura = cookieSegura;
    }

    @PostMapping("/login")
    public ResponseEntity<SesionRespuesta> login(@Valid @RequestBody Login datos, HttpServletRequest request) {
        return responder(servicio.login(datos.email(), datos.password(), request.getRemoteAddr()));
    }

    @PostMapping("/refresh")
    public ResponseEntity<SesionRespuesta> refresh(@CookieValue(name = COOKIE, required = false) String token) {
        return responder(servicio.renovar(token));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@CookieValue(name = COOKIE, required = false) String token) {
        servicio.cerrar(token);
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, cookie("", Duration.ZERO)).build();
    }

    @GetMapping("/yo")
    public UsuarioActual yo(@AuthenticationPrincipal UsuarioActual actual) {
        return actual;
    }

    private ResponseEntity<SesionRespuesta> responder(Sesion s) {
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie(s.refreshToken(), duracionSesion))
                .body(new SesionRespuesta(s.accessToken(), s.usuario()));
    }

    private String cookie(String valor, Duration duracion) {
        return ResponseCookie.from(COOKIE, valor).httpOnly(true).secure(cookieSegura)
                .sameSite("Strict").path("/api/auth").maxAge(duracion).build().toString();
    }
}
