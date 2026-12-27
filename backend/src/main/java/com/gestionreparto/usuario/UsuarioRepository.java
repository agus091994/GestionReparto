package com.gestionreparto.usuario;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {

    Optional<Usuario> findByEmail(String email);

    /** Para asignarle algo: vacío si no existe, está inactivo o no es vendedor. */
    default Optional<Usuario> vendedorActivo(Long id) {
        return findById(id).filter(u -> u.isActivo() && u.getRol() == Rol.VENDEDOR);
    }

    boolean existsByRol(Rol rol);

    List<Usuario> findAllByOrderByNombre();

    List<Usuario> findByRolAndActivoTrueOrderByNombre(Rol rol);
}
