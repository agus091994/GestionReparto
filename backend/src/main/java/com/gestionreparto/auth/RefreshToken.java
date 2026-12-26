package com.gestionreparto.auth;

import com.gestionreparto.usuario.Usuario;
import jakarta.persistence.*;
import java.time.Instant;

/** Se guarda solo el hash: quien lea la base no puede usar las sesiones. */
@Entity
@Table(name = "refresh_token")
public class RefreshToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Usuario usuario;
    private String tokenHash;
    private Instant venceEn;
    private Instant rotadoEn;
    private Instant revocadoEn;

    protected RefreshToken() {
    }

    RefreshToken(Usuario usuario, String tokenHash, Instant venceEn) {
        this.usuario = usuario;
        this.tokenHash = tokenHash;
        this.venceEn = venceEn;
    }

    Usuario getUsuario() { return usuario; }
    Instant getVenceEn() { return venceEn; }
    Instant getRotadoEn() { return rotadoEn; }
    Instant getRevocadoEn() { return revocadoEn; }
    void rotar(Instant ahora) { this.rotadoEn = ahora; }
    void revocar(Instant ahora) { this.revocadoEn = ahora; }
}
