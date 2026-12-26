package com.gestionreparto.vehiculo;

import com.gestionreparto.comun.Texto;
import com.gestionreparto.usuario.Usuario;
import jakarta.persistence.*;
import java.util.Locale;

@Entity
@Table(name = "vehiculo")
public class Vehiculo {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String patente;
    private String descripcion;
    @ManyToOne(fetch = FetchType.LAZY)
    private Usuario vendedor;
    private boolean activo = true;

    protected Vehiculo() {
    }

    public Vehiculo(String patente, String descripcion, Usuario vendedor) {
        actualizar(patente, descripcion, vendedor);
    }

    public void actualizar(String patente, String descripcion, Usuario vendedor) {
        this.patente = normalizarPatente(patente);
        this.descripcion = Texto.oNulo(descripcion);
        this.vendedor = vendedor;
    }

    public static String normalizarPatente(String patente) {
        return patente.replaceAll("[\\s-]", "").toUpperCase(Locale.ROOT);
    }

    public Long getId() { return id; }
    public String getPatente() { return patente; }
    public String getDescripcion() { return descripcion; }
    public Usuario getVendedor() { return vendedor; }
    public boolean isActivo() { return activo; }

    /** Al desactivarlo se libera al vendedor para asignarle otro. */
    public void cambiarEstado(boolean activo) {
        this.activo = activo;
        if (!activo) {
            this.vendedor = null;
        }
    }
}
