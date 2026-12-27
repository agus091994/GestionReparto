package com.gestionreparto.comun;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record Anulacion(@NotBlank @Size(max = 300) String motivo) {
}
