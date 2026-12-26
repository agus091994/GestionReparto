package com.gestionreparto.comun.seguridad;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.nio.charset.StandardCharsets;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import tools.jackson.databind.json.JsonMapper;

@Configuration
@EnableMethodSecurity
public class SeguridadConfig {

    @Bean
    SecurityFilterChain filtros(HttpSecurity http, AutenticadorJwt autenticador, JsonMapper json) {
        AuthenticationEntryPoint sinSesion = (request, response, e) -> {
            var problema = ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, "Iniciá sesión para continuar");
            response.setStatus(HttpStatus.UNAUTHORIZED.value());
            response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.getWriter().write(json.writeValueAsString(problema));
        };
        return http
                // La API usa el header Authorization; la única cookie es SameSite=Strict y solo va a /api/auth
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a
                        .requestMatchers("/api/auth/login", "/api/auth/refresh", "/api/auth/logout").permitAll()
                        // Un <img> no puede mandar el token: el nombre del archivo es un UUID al azar
                        .requestMatchers(HttpMethod.GET, "/api/archivos/*").permitAll()
                        .requestMatchers("/actuator/health", "/error").permitAll()
                        // El WebSocket se autentica en el CONNECT de STOMP, no en el handshake
                        .requestMatchers("/ws").permitAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(o -> o
                        .authenticationEntryPoint(sinSesion)
                        .jwt(j -> j.jwtAuthenticationConverter(autenticador::autenticar)))
                .exceptionHandling(e -> e.authenticationEntryPoint(sinSesion))
                .build();
    }

    @Bean
    JwtDecoder jwtDecoder(JwtPropiedades props) {
        return NimbusJwtDecoder.withSecretKey(clave(props)).macAlgorithm(MacAlgorithm.HS256).build();
    }

    @Bean
    JwtEncoder jwtEncoder(JwtPropiedades props) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(clave(props)));
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    private static SecretKey clave(JwtPropiedades props) {
        return new SecretKeySpec(props.secreto().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }
}
