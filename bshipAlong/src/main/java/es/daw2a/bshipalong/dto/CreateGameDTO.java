package es.daw2a.bshipalong.dto;
import jakarta.validation.constraints.*;

public record CreateGameDTO(@Min(5) @Max(20) int boardSize) {}