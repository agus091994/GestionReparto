package com.gestionreparto.usuario;

import com.gestionreparto.usuario.UsuarioDtos.CrearUsuario;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** Crea el primer administrador desde las variables de entorno, solo si no hay ninguno. */
@Component
class PrimerAdmin implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(PrimerAdmin.class);

    private final UsuarioRepository usuarios;
    private final UsuarioService servicio;
    private final String email;
    private final String password;

    PrimerAdmin(UsuarioRepository usuarios, UsuarioService servicio,
                @Value("${app.admin.email}") String email, @Value("${app.admin.password}") String password) {
        this.usuarios = usuarios;
        this.servicio = servicio;
        this.email = email;
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (usuarios.existsByRol(Rol.ADMIN)) {
            return;
        }
        if (email.isBlank() || password.isBlank()) {
            log.warn("No hay administradores: definí ADMIN_EMAIL y ADMIN_PASSWORD y reiniciá");
            return;
        }
        servicio.crear(new CrearUsuario("Administrador", email, password, Rol.ADMIN));
        log.info("Se creó el primer administrador");
    }
}
