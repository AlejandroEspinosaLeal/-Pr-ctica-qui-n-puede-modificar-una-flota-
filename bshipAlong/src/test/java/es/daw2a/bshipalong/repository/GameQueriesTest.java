package es.daw2a.bshipalong.repository;

import es.daw2a.bshipalong.domain.Game;
import es.daw2a.bshipalong.domain.GameStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.domain.Sort;

import static org.assertj.core.api.Assertions.assertThat;

import org.springframework.data.domain.PageRequest;

@SpringBootTest
@Transactional
class GameQueriesTest {
    @Autowired
    GameRepository games;

    @Test
    void derivedQueryReturnsOnlyActiveGamesWithRequestedStatus() {
        Game pending = games.save(new Game(8));
        Game running = new Game(10);
        running.setStatus(GameStatus.IN_PROGRESS);
        games.save(running);
        Game cancelled = new Game(12);
        cancelled.cancel();
        games.save(cancelled);
        games.flush();

        assertThat(games.findByActiveTrueAndStatus(GameStatus.PENDING))
                .extracting(Game::getId)
                .containsExactly(pending.getId());
    }

    @Test
    void jpqlReturnsOnlyActiveGamesWithMinimumBoardSize() {
        games.save(new Game(8));
        Game large = games.save(new Game(12));
        Game cancelled = new Game(15);
        cancelled.cancel();
        games.save(cancelled);
        games.flush();

        assertThat(games.findActiveWithMinimumBoardSize(10))
                .extracting(Game::getId)
                .containsExactly(large.getId());
    }

    @Test
    void activeQueryExcludesCancelledGames() {
        Game active = games.save(new Game(8));
        Game cancelled = new Game(12);
        cancelled.cancel();
        games.save(cancelled);
        games.flush();

        assertThat(games.findByActiveTrue())
                .extracting(Game::getId)
                .contains(active.getId())
                .doesNotContain(cancelled.getId());
    }

    @Test
    void activeGamesCanBeSortedBySizeAndId() {
        Game firstSmall = games.save(new Game(8));
        Game secondSmall = games.save(new Game(8));
        Game large = games.save(new Game(12));
        Game cancelled = new Game(8);
        cancelled.cancel();
        games.save(cancelled);
        games.flush();

        var sort = Sort.by("boardSize")
                .and(Sort.by("id"));
        long smallerId = Math.min(firstSmall.getId(), secondSmall.getId());
        long largerId = Math.max(firstSmall.getId(), secondSmall.getId());

        assertThat(games.findByActiveTrue(sort))
                .extracting(Game::getId)
                .containsExactly(smallerId, largerId, large.getId());
    }

    @Test
    void activeGamesAreSortedAndPaged() {
        Game firstSmall = games.save(new Game(8));
        Game secondSmall = games.save(new Game(8));
        Game large = games.save(new Game(12));
        Game cancelled = new Game(15);
        cancelled.cancel();
        games.save(cancelled);
        games.flush();

        var sort = Sort.by("boardSize").and(Sort.by("id"));
        var first = games.findByActiveTrue(PageRequest.of(0, 2, sort));
        var second = games.findByActiveTrue(PageRequest.of(1, 2, sort));
        var empty = games.findByActiveTrue(PageRequest.of(2, 2, sort));

        long smallerId = Math.min(firstSmall.getId(), secondSmall.getId());
        long largerId = Math.max(firstSmall.getId(), secondSmall.getId());
        assertThat(first.getContent()).extracting(Game::getId)
                .containsExactly(smallerId, largerId);
        assertThat(second.getContent()).extracting(Game::getId)
                .containsExactly(large.getId());
        assertThat(empty.getContent()).isEmpty();
        assertThat(first.getTotalElements()).isEqualTo(3);
        assertThat(first.getTotalPages()).isEqualTo(2);
    }

    @Test
    void pagedQueryCombinesActiveAndStatus() {
        Game pending = games.save(new Game(8));
        Game running = new Game(10);
        running.setStatus(GameStatus.IN_PROGRESS);
        games.save(running);
        Game cancelled = new Game(12);
        cancelled.cancel();
        games.save(cancelled);
        games.flush();

        var request =PageRequest.of(0, 2, Sort.by("id"));
        var page = games.findByActiveTrueAndStatus(GameStatus.PENDING, request);

        assertThat(page.getContent()).extracting(Game::getId)
                .containsExactly(pending.getId());
        assertThat(page.getTotalElements()).isEqualTo(1);
    }
}