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
        boolean usaYoutubeApi
) {}
