package com.gestionreparto.comun.seguridad;

import com.gestionreparto.usuario.Rol;

/** Usuario autenticado del request. */
public record UsuarioActual(Long id, String nombre, Rol rol) {

    public boolean esAdmin() {
        return rol == Rol.ADMIN;
    }
}
