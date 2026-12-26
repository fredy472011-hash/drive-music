package com.fredy.drivemusic.model;

import java.util.List;

public record DescubrirResponse(
        int nuevosAgregados,
        String fuente,
        EstadoRecomendacion estado,
        List<Track> resultadosBusqueda
) {
    public DescubrirResponse(int nuevosAgregados, String fuente, EstadoRecomendacion estado) {
        this(nuevosAgregados, fuente, estado, List.of());
    }
}
