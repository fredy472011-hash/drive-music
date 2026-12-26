package com.fredy.drivemusic.model;

public record Track(
        String id,
        String youtubeId,
        String titulo,
        String artista,
        String canal,
        Categoria categoria,
        String etiqueta,
        int puntajeBase
) {}
