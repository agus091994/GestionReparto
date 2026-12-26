package com.gestionreparto.usuario;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.Locale;

@Entity
@Table(name = "usuario")
public class Usuario {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String nombre;
    private String email;
    private String passwordHash;
    @Enumerated(EnumType.STRING)
    private Rol rol;
    private boolean activo = true;
    private Instant creadoEn = Instant.now();

    protected Usuario() {
    }

    public Usuario(String nombre, String email, String passwordHash, Rol rol) {
        this.passwordHash = passwordHash;
        actualizar(nombre, email, rol);
    }

    public void actualizar(String nombre, String email, Rol rol) {
        this.nombre = nombre.strip();
        this.email = normalizarEmail(email);
        this.rol = rol;
    }

    public static String normalizarEmail(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    public Long getId() { return id; }
    public String getNombre() { return nombre; }
    public String getEmail() { return email; }
    public String getPasswordHash() { return passwordHash; }
    public Rol getRol() { return rol; }
    public boolean isActivo() { return activo; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
    public void setActivo(boolean activo) { this.activo = activo; }
}
