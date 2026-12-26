package com.gestionreparto.producto;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface HistorialPrecioRepository extends JpaRepository<HistorialPrecio, Long> {

    @Query("select h from HistorialPrecio h join fetch h.usuario where h.producto.id = :productoId order by h.fecha desc, h.id desc")
    List<HistorialPrecio> delProducto(Long productoId);
}
