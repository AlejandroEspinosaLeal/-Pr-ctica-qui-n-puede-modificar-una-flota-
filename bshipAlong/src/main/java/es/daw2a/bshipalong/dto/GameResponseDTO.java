package es.daw2a.bshipalong.dto;
import java.time.LocalDateTime;
import java.util.List;

public record GameResponseDTO(Long id, int boardSize, String status,
                              LocalDateTime createdAt, List<ShipDTO> ships, List<AttackDTO> attacks,
                              Long creatorBoardId, Long turnBoardId, Long winnerBoardId, Long ownBoardId) {
    public GameResponseDTO(Long id, int boardSize, String status, LocalDateTime createdAt,
                           List<ShipDTO> ships, List<AttackDTO> attacks) {
        this(id, boardSize, status, createdAt, ships, attacks, null, null, null, null);
    }
    // Tipos de salida incluidos dentro de la respuesta de una partida.
    public record ShipDTO(Long id, String shipName, Integer length,
                          Integer startX, Integer startY, Boolean isHorizontal, boolean sunk) {}
    public record AttackDTO(Long id, int x, int y, boolean hit, LocalDateTime createdAt, Long targetBoardId) {}
}
