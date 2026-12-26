package com.fredy.drivemusic.model;

import jakarta.validation.constraints.NotNull;

public record VotoRequest(@NotNull TipoVoto tipo) {
    public enum TipoVoto {
        LIKE,
        UNLIKE,
        DISLIKE,
        SKIP
    }
}
