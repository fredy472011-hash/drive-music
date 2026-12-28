package com.fredy.drivemusic.model;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public record EscuchaRequest(@Min(1) @Max(120) int segundos, boolean completa) {
}
