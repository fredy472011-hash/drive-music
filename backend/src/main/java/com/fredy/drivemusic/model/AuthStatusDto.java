package com.fredy.drivemusic.model;

public record AuthStatusDto(
        boolean autenticado,
        boolean oauthHabilitado,
        String usuarioId,
        String nombre,
        String email,
        String avatarUrl,
        String rol,
        String token
) {
    public AuthStatusDto(
            boolean autenticado,
            boolean oauthHabilitado,
            String usuarioId,
            String nombre,
            String email,
            String avatarUrl) {
        this(autenticado, oauthHabilitado, usuarioId, nombre, email, avatarUrl, "USUARIO", "");
    }
}
