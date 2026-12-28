package com.fredy.drivemusic.model;

import java.util.List;
import java.util.Map;

public record EstadoRecomendacion(
        Track actual,
        List<Track> cola,
        List<Track> favoritos,
        Map<Categoria, Integer> afinidad,
        List<String> artistasFavoritos,
        int totalCatalogo,
        boolean usaYoutubeApi,
        boolean usaGeminiIa,
        long minutosEscuchadosTotales,
        List<TrackEscuchadaDto> topEscuchadas
) {
    public EstadoRecomendacion(
            Track actual,
            List<Track> cola,
            List<Track> favoritos,
            Map<Categoria, Integer> afinidad,
            List<String> artistasFavoritos,
            int totalCatalogo,
            boolean usaYoutubeApi,
            boolean usaGeminiIa) {
        this(actual, cola, favoritos, afinidad, artistasFavoritos, totalCatalogo, usaYoutubeApi, usaGeminiIa, 0L, List.of());
    }

    public EstadoRecomendacion(
            Track actual,
            List<Track> cola,
            List<Track> favoritos,
            Map<Categoria, Integer> afinidad,
            List<String> artistasFavoritos,
            int totalCatalogo,
            boolean usaYoutubeApi) {
        this(actual, cola, favoritos, afinidad, artistasFavoritos, totalCatalogo, usaYoutubeApi, false, 0L, List.of());
    }
}
