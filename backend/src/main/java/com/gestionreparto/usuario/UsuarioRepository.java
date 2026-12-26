package com.gestionreparto.usuario;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {

    Optional<Usuario> findByEmail(String email);

    boolean existsByRol(Rol rol);

    List<Usuario> findAllByOrderByNombre();

    List<Usuario> findByRolAndActivoTrueOrderByNombre(Rol rol);
}
