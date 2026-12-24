package com.fredy.drivemusic.model;

public record DescubrirResponse(
        int nuevosAgregados,
        String fuente,
        EstadoRecomendacion estado
) {}
