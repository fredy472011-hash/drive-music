package com.fredy.drivemusic.model;

import jakarta.validation.constraints.NotBlank;

public record AgregarTrackRequest(
        @NotBlank(message = "Pegá un enlace o ID de YouTube")
        String urlYoutube,
        Categoria categoria,
        String etiqueta
) {}
