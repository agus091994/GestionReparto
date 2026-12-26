package com.gestionreparto.cliente;

import com.gestionreparto.comun.Texto;
import com.gestionreparto.usuario.Usuario;
import jakarta.persistence.*;
import java.math.BigDecimal;
import org.hibernate.annotations.DynamicUpdate;

/** DynamicUpdate: editar los datos nunca reescribe el saldo que otra transacción está cambiando. */
@Entity
@DynamicUpdate
@Table(name = "cliente")
public class Cliente {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String nombre;
    private String telefono;
    private String direccion;
    private BigDecimal latitud;
    private BigDecimal longitud;
    private String notas;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Usuario vendedor;
    private BigDecimal saldo = BigDecimal.ZERO;
    private boolean activo = true;
    private String busqueda;

    protected Cliente() {
    }

    public Cliente(Usuario vendedor) {
        this.vendedor = vendedor;
    }

    public void actualizar(String nombre, String telefono, String direccion, BigDecimal latitud, BigDecimal longitud,
                           String notas) {
        this.nombre = nombre.strip();
        this.telefono = telefono;
        this.direccion = direccion.strip();
        this.latitud = latitud;
        this.longitud = longitud;
        this.notas = Texto.oNulo(notas);
        this.busqueda = Texto.normalizar(this.nombre + " " + this.direccion + " " + this.telefono);
    }

    public Long getId() { return id; }
    public String getNombre() { return nombre; }
    public String getTelefono() { return telefono; }
    public String getDireccion() { return direccion; }
    public BigDecimal getLatitud() { return latitud; }
    public BigDecimal getLongitud() { return longitud; }
    public String getNotas() { return notas; }
    public Usuario getVendedor() { return vendedor; }
    public BigDecimal getSaldo() { return saldo; }
    public boolean isActivo() { return activo; }
    public void setActivo(boolean activo) { this.activo = activo; }
}
