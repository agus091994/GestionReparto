package com.gestionreparto.comun;

import jakarta.validation.constraints.NotNull;

public record CambiarEstado(@NotNull Boolean activo) {
}
