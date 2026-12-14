package es.daw2a.bshipalong.repository;

import es.daw2a.bshipalong.domain.Game;
import es.daw2a.bshipalong.domain.GameStatus;
import es.daw2a.bshipalong.dto.GameSummaryProjection;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Transactional
class GameSummaryQueriesTest {

    @Autowired
    private GameRepository games;

    @Test
    void firstPageContainsOnlyActiveSummaryFields() {
        Game first = save(8, GameStatus.PENDING, true, 1);
        save(9, GameStatus.IN_PROGRESS, true, 2);
        save(10, GameStatus.CANCELLED, false, 3);

        Page<GameSummaryProjection> page = games.findActiveSummaries(
                PageRequest.of(0, 1, Sort.by("id").ascending()));

        assertThat(page.getTotalElements()).isEqualTo(2);
        assertThat(page.getTotalPages()).isEqualTo(2);
        assertThat(page.getNumber()).isZero();
        assertThat(page.getContent()).singleElement().satisfies(summary -> {
            assertThat(summary.id()).isEqualTo(first.getId());
            assertThat(summary.boardSize()).isEqualTo(8);
            assertThat(summary.status()).isEqualTo(GameStatus.PENDING);
            assertThat(summary.createdAt()).isEqualTo(first.getCreatedAt());
        });
    }

    @Test
    void secondPageHasRemainingActiveGame() {
        save(8, GameStatus.PENDING, true, 1);
        Game second = save(9, GameStatus.IN_PROGRESS, true, 2);

        Page<GameSummaryProjection> page = games.findActiveSummaries(
                PageRequest.of(1, 1, Sort.by("id").ascending()));

        assertThat(page.getTotalElements()).isEqualTo(2);
        assertThat(page.getTotalPages()).isEqualTo(2);
        assertThat(page.getNumber()).isEqualTo(1);
        assertThat(page.getContent()).extracting(GameSummaryProjection::id)
                .containsExactly(second.getId());
    }

    @Test
    void pageBeyondLastHasNoContent() {
        save(8, GameStatus.PENDING, true, 1);

        Page<GameSummaryProjection> page = games.findActiveSummaries(
                PageRequest.of(1, 5, Sort.by("id").ascending()));

        assertThat(page).isEmpty();
        assertThat(page.getTotalElements()).isOne();
        assertThat(page.getTotalPages()).isOne();
        assertThat(page.getNumber()).isEqualTo(1);
    }

    @Test
    void cancelledGameIsExcludedByActiveFilter() {
        save(8, GameStatus.PENDING, true, 1);
        Game cancelled = save(9, GameStatus.CANCELLED, false, 2);

        Page<GameSummaryProjection> page = games.findActiveSummaries(
                PageRequest.of(0, 10, Sort.by("id").ascending()));

        assertThat(page.getContent()).extracting(GameSummaryProjection::id)
                .doesNotContain(cancelled.getId());
    }

    @Test
    void statusFilterKeepsActiveGamesWithRequestedStatus() {
        Game matching = save(8, GameStatus.PENDING, true, 1);
        save(9, GameStatus.IN_PROGRESS, true, 2);
        save(10, GameStatus.PENDING, false, 3);

        Page<GameSummaryProjection> page = games.findActiveSummariesByStatus(
                GameStatus.PENDING,
                PageRequest.of(0, 10, Sort.by("id").ascending()));

        assertThat(page.getContent()).extracting(GameSummaryProjection::id)
                .containsExactly(matching.getId());
        assertThat(page.getTotalElements()).isOne();
        assertThat(page.getTotalPages()).isOne();
    }

    private Game save(int boardSize, GameStatus status, boolean active, int minutes) {
        Game game = new Game(boardSize);
        game.setStatus(status);
        game.setActive(active);
        game.setCreatedAt(LocalDateTime.of(2026, 1, 1, 12, minutes));
        return games.saveAndFlush(game);
    }
}