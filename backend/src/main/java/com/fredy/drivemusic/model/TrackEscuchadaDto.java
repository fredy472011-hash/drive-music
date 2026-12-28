package com.fredy.drivemusic.model;

public record TrackEscuchadaDto(
        String id,
        String titulo,
        String artista,
        String youtubeId,
        long segundosEscuchados,
        int reproducciones,
        Categoria categoria
) {
    public TrackEscuchadaDto(
            String id,
            String titulo,
            String artista,
            String youtubeId,
            long segundosEscuchados,
            int reproducciones) {
        this(id, titulo, artista, youtubeId, segundosEscuchados, reproducciones, Categoria.POP);
    }
}
