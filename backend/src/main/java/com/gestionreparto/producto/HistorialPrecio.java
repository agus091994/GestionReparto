package com.gestionreparto.producto;

import com.gestionreparto.usuario.Usuario;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "historial_precio")
public class HistorialPrecio {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Producto producto;
    private BigDecimal anterior;
    private BigDecimal nuevo;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Usuario usuario;
    private Instant fecha = Instant.now();

    protected HistorialPrecio() {
    }

    HistorialPrecio(Producto producto, BigDecimal anterior, BigDecimal nuevo, Usuario usuario) {
        this.producto = producto;
        this.anterior = anterior;
        this.nuevo = nuevo;
        this.usuario = usuario;
    }

    BigDecimal getAnterior() { return anterior; }
    BigDecimal getNuevo() { return nuevo; }
    Usuario getUsuario() { return usuario; }
    Instant getFecha() { return fecha; }
}
