package com.gestionreparto.cliente;

import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface ClienteRepository extends JpaRepository<Cliente, Long> {

    @Query("""
            select c from Cliente c join fetch c.vendedor v
            where c.activo = :activos
              and (:vendedorId is null or v.id = :vendedorId)
              and (:conDeuda = false or c.saldo > 0)
              and c.busqueda like :patron escape '!'
            order by lower(c.nombre), c.id
            """)
    Slice<Cliente> buscar(String patron, boolean conDeuda, boolean activos, Long vendedorId, Pageable pagina);

    @Query("select c from Cliente c join fetch c.vendedor where c.id = :id")
    Optional<Cliente> buscarConVendedor(Long id);

    @Query(value = "SELECT EXISTS (SELECT 1 FROM pedido WHERE cliente_id = :id AND estado = 'PENDIENTE')", nativeQuery = true)
    boolean tienePedidosPendientes(Long id);

    @Query(value = "SELECT EXISTS (SELECT 1 FROM transferencia WHERE cliente_id = :id AND estado = 'PENDIENTE')", nativeQuery = true)
    boolean tieneTransferenciaPendiente(Long id);

    /** Mientras estuvo de baja no había que visitarlo. */
    @Modifying
    @Query(value = "UPDATE dia_visita SET desde = :hoy WHERE cliente_id = :id", nativeQuery = true)
    void reiniciarDiasDeVisita(Long id, LocalDate hoy);

    @Modifying
    @Query(value = "INSERT INTO dia_visita (cliente_id, dia, desde) VALUES (:id, :dia, :hoy)", nativeQuery = true)
    void agregarDiaDeVisita(Long id, int dia, LocalDate hoy);

    /** Llamarlo antes de leer el cliente en la transacción: si ya está cargado, no refresca sus datos. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Cliente c where c.id = :id")
    Optional<Cliente> bloquear(Long id);
}
