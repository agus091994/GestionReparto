package com.gestionreparto.usuario;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class UsuarioDtos {

    private UsuarioDtos() {
    }

    public record CrearUsuario(
            @NotBlank @Size(max = 100) String nombre,
            @NotBlank @Email @Size(max = 150) String email,
            @NotBlank @Size(min = 8, max = 72) String password,
            @NotNull Rol rol) {
    }

    /** La contraseña es opcional: si no viene, se conserva la actual. */
    public record EditarUsuario(
            @NotBlank @Size(max = 100) String nombre,
            @NotBlank @Email @Size(max = 150) String email,
            @Size(min = 8, max = 72) String password,
            @NotNull Rol rol) {
    }

    public record CambiarEstado(@NotNull Boolean activo) {
    }

    public record UsuarioRespuesta(Long id, String nombre, String email, Rol rol, boolean activo) {
        public static UsuarioRespuesta de(Usuario u) {
            return new UsuarioRespuesta(u.getId(), u.getNombre(), u.getEmail(), u.getRol(), u.isActivo());
        }
    }

    public record VendedorRespuesta(Long id, String nombre) {
    }
}
