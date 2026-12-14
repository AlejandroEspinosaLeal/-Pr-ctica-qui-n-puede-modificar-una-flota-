package es.daw2a.bshipalong;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import java.util.UUID;
import static org.assertj.core.api.Assertions.assertThat;

class SchemaEvolutionTest {
    @Test void upgradesExistingGamesWithoutLosingRows() {
        String url = "jdbc:h2:mem:upgrade_" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1";
        var source = new DriverManagerDataSource(url, "sa", "");
        Flyway.configure().dataSource(source).target("1").load().migrate();
        var jdbc = new JdbcTemplate(source);
        jdbc.update("INSERT INTO games(status) VALUES (?)", "PENDING");
        jdbc.update("INSERT INTO games(status) VALUES (?)", "FINISHED");

        Flyway.configure().dataSource(source).load().migrate();

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM game", Integer.class)).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT board_size FROM game WHERE id=1", Integer.class))
                .isEqualTo(10);
        assertThat(jdbc.queryForObject("SELECT active FROM game WHERE id=1", Boolean.class)).isTrue();
        assertThat(jdbc.queryForObject("SELECT status FROM game WHERE id=2", String.class))
                .isEqualTo("WON");
        assertThat(jdbc.queryForObject("SELECT created_at FROM game WHERE id=1", Object.class))
                .isNotNull();
    }
}