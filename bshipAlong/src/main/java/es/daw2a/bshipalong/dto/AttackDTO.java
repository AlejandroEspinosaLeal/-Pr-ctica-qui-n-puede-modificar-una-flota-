package es.daw2a.bshipalong.dto;
import jakarta.validation.constraints.*;

public record AttackDTO(@NotNull @Min(0) Integer x, @NotNull @Min(0) Integer y) {}

