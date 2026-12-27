package com.gestionreparto.cliente;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.Set;

public final class ClienteDtos {

    private ClienteDtos() {
    }

    /**
     * vendedorId lo usa solo el admin y solo al crear: después, el cambio es una transferencia.
     * dias (1 es lunes y 7 domingo) también vale solo al crear: después se cambian en los días de visita.
     */
    public record DatosCliente(
            @NotBlank @Size(max = 120) String nombre,
            @NotBlank @Size(max = 30) String telefono,
            @NotBlank @Size(max = 200) String direccion,
            @DecimalMin("-90") @DecimalMax("90") BigDecimal latitud,
            @DecimalMin("-180") @DecimalMax("180") BigDecimal longitud,
            @Size(max = 1000) String notas,
            Long vendedorId,
            Set<@NotNull @Min(1) @Max(7) Integer> dias) {
    }

    public record ClienteRespuesta(Long id, String nombre, String telefono, String direccion, BigDecimal latitud,
                                   BigDecimal longitud, String notas, Long vendedorId, String vendedor,
                                   BigDecimal saldo, boolean activo) {
        public static ClienteRespuesta de(Cliente c) {
            return new ClienteRespuesta(c.getId(), c.getNombre(), c.getTelefono(), c.getDireccion(), c.getLatitud(),
                    c.getLongitud(), c.getNotas(), c.getVendedor().getId(), c.getVendedor().getNombre(),
                    c.getSaldo(), c.isActivo());
        }
    }
}
