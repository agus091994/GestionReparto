package com.gestionreparto.vehiculo;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface VehiculoRepository extends JpaRepository<Vehiculo, Long> {

    Optional<Vehiculo> findByPatente(String patente);

    Optional<Vehiculo> findByVendedorId(Long vendedorId);

    /** Para mover stock: varios a la vez, pero nadie reasigna ni desactiva el vehículo mientras tanto. */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select v from Vehiculo v where v.id = :id")
    Optional<Vehiculo> retener(Long id);

    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select v from Vehiculo v where v.vendedor.id = :vendedorId")
    Optional<Vehiculo> retenerDeVendedor(Long vendedorId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from Vehiculo v where v.id = :id")
    Optional<Vehiculo> bloquear(Long id);
}
