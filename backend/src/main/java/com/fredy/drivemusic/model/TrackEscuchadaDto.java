package com.fredy.drivemusic.model;

public record TrackEscuchadaDto(
        String id,
        String titulo,
        String artista,
        String youtubeId,
        long segundosEscuchados,
        int reproducciones
) {
}
