package es.daw2a.bshipalong.repository;

import es.daw2a.bshipalong.domain.Game;
import es.daw2a.bshipalong.domain.GameStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("postgres")
@Transactional
class PostgresVerificationIT {
    @Autowired JdbcTemplate jdbc;
    @Autowired GameRepository games;

    @Test
    void migrationsAndQueriesWorkOnPostgres() {
        assertThat(jdbc.queryForObject(
                "select count(*) from flyway_schema_history where success = true",
                Integer.class)).isEqualTo(11);
        Game pending = games.saveAndFlush(new Game(8));
        Game big = games.saveAndFlush(new Game(12));
        Game cancelled = new Game(15);
        cancelled.cancel();
        games.saveAndFlush(cancelled);

        assertThat(games.findByActiveTrueAndStatus(GameStatus.PENDING))
                .extracting(Game::getId).contains(pending.getId(), big.getId())
                .doesNotContain(cancelled.getId());
        assertThat(games.findActiveWithMinimumBoardSize(10))
                .extracting(Game::getId).contains(big.getId())
                .doesNotContain(pending.getId(), cancelled.getId());
    }
}
