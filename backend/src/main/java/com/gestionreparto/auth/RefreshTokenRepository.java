package com.gestionreparto.auth;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<RefreshToken> findByTokenHash(String tokenHash);

    @Modifying(flushAutomatically = true)
    @Query("update RefreshToken t set t.revocadoEn = :ahora where t.usuario.id = :usuarioId and t.revocadoEn is null")
    void revocarTodos(Long usuarioId, Instant ahora);

    @Modifying
    @Query("delete from RefreshToken t where t.usuario.id = :usuarioId and t.venceEn < :ahora")
    void borrarVencidos(Long usuarioId, Instant ahora);
}
