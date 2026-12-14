package es.daw2a.bshipalong.dto;

import es.daw2a.bshipalong.domain.GameStatus;

import java.time.LocalDateTime;

public record GameSummaryProjection(
        Long id,
        int boardSize,
        GameStatus status,
        LocalDateTime createdAt
) {
}