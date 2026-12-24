package com.fredy.drivemusic.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record AgregarTrackRequest(
        @NotBlank(message = "Pegá un enlace o ID de YouTube")
        String urlYoutube,
        @NotNull(message = "Elegí una categoría")
        Categoria categoria,
        String etiqueta
) {}
