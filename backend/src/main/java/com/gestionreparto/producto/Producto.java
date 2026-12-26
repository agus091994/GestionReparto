package com.gestionreparto.producto;

import com.gestionreparto.comun.Texto;
import jakarta.persistence.*;
import java.math.BigDecimal;
import org.hibernate.annotations.DynamicUpdate;

@Entity
@DynamicUpdate
@Table(name = "producto")
public class Producto {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String nombre;
    private String descripcion;
    private BigDecimal precio;
    private String imagenRuta;
    private String miniaturaRuta;
    private boolean activo = true;

    protected Producto() {
    }

    public Producto(String nombre, String descripcion, BigDecimal precio) {
        this.precio = precio;
        actualizar(nombre, descripcion);
    }

    public void actualizar(String nombre, String descripcion) {
        this.nombre = nombre.strip();
        this.descripcion = Texto.oNulo(descripcion);
    }

    public void setImagen(String imagenRuta, String miniaturaRuta) {
        this.imagenRuta = imagenRuta;
        this.miniaturaRuta = miniaturaRuta;
    }

    public Long getId() { return id; }
    public String getNombre() { return nombre; }
    public String getDescripcion() { return descripcion; }
    public BigDecimal getPrecio() { return precio; }
    public String getImagenRuta() { return imagenRuta; }
    public String getMiniaturaRuta() { return miniaturaRuta; }
    public boolean isActivo() { return activo; }
    public void setPrecio(BigDecimal precio) { this.precio = precio; }
    public void setActivo(boolean activo) { this.activo = activo; }
}
