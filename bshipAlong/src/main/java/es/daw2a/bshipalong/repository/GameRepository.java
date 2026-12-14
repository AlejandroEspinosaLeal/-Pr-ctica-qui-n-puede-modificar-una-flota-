package es.daw2a.bshipalong.repository;

import es.daw2a.bshipalong.domain.Game;
import es.daw2a.bshipalong.domain.GameStatus;
import es.daw2a.bshipalong.dto.GameSummaryProjection;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;

public interface GameRepository extends JpaRepository<Game, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select g from Game g where g.id = :id")
    Optional<Game> findForUpdate(@Param("id") Long id);
    List<Game> findByActiveTrueAndStatus(GameStatus status);

    @Query("select g from Game g where g.active = true and g.boardSize >= :minSize")
    List<Game> findActiveWithMinimumBoardSize(@Param("minSize") int minSize);

    List<Game> findByActiveTrue();
    List<Game> findByActiveTrue(Sort sort);

    Page<Game> findByActiveTrue(Pageable pageable);
    Page<Game> findByActiveTrueAndStatus(GameStatus status, Pageable pageable);

    @Query(value = """
        select new es.daw2a.bshipalong.dto.GameSummaryProjection(
            g.id, g.boardSize, g.status, g.createdAt
        )
        from Game g
        where g.active = true
        """,
            countQuery = """
        select count(g)
        from Game g
        where g.active = true
        """)
    Page<GameSummaryProjection> findActiveSummaries(Pageable pageable);

    @Query(value = """
        select new es.daw2a.bshipalong.dto.GameSummaryProjection(
            g.id, g.boardSize, g.status, g.createdAt
        )
        from Game g
        where g.active = true
          and g.status = :status
        """,
            countQuery = """
        select count(g)
        from Game g
        where g.active = true
          and g.status = :status
        """)
    Page<GameSummaryProjection> findActiveSummariesByStatus(
            @Param("status") GameStatus status,Pageable pageable);
}
