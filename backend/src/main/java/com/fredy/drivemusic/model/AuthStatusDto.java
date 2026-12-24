package com.fredy.drivemusic.model;

public record AuthStatusDto(
        boolean autenticado,
        boolean oauthHabilitado,
        String usuarioId,
        String nombre,
        String email,
        String avatarUrl
) {}
