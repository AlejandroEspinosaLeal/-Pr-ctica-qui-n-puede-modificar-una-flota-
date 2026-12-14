package es.daw2a.bshipalong.repository;

import es.daw2a.bshipalong.domain.Board;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface BoardRepository extends JpaRepository<Board, Long> {
    // Conserva la resolución del tablero único de las partidas legadas.
    Optional<Board> findFirstByGame_Id(Long gameId);
    List<Board> findByGame_IdOrderByIdAsc(Long gameId);
    Optional<Board> findByGame_IdAndPlayer_Id(Long gameId, Long playerId);
}
