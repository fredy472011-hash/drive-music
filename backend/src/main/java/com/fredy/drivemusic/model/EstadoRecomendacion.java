package com.fredy.drivemusic.model;

import java.util.List;
import java.util.Map;

public record EstadoRecomendacion(
        Track actual,
        List<Track> cola,
        Map<Categoria, Integer> afinidad
) {}
