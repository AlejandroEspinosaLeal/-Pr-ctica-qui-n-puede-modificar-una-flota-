package es.daw2a.bshipalong;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import javax.sql.DataSource;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Verificación del corte A del plan 14c: la migración V9 hereda un tablero por
 * cada partida existente y reasigna barcos e impactos sin perder filas.
 *
 * Patrón de SchemaEvolutionTest: se migra hasta V8, se insertan datos
 * representativos (partida con barcos e impactos, partida vacía) y después se
 * aplica el resto de migraciones (V9). Así la migración trabaja sobre una BD
 * con datos, no sobre una BD vacía.
 */
class BoardMigrationTest {

    @Test
    void inheritsExistingShipsAndAttacksWithoutLosingRows() {
        String url = "jdbc:h2:mem:board_" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1";
        var source = new DriverManagerDataSource(url, "sa", "");
        runInheritanceScenario(source);
    }

    /**
     * La misma verificación contra PostgreSQL, solo si se pasa
     * -Dboard.pg=true -Dboard.pg.url=... -Dboard.pg.user=... -Dboard.pg.password=...
     * (BD de prueba aislada; nunca la BD del aula).
     */
    @Test
    @EnabledIfSystemProperty(named = "board.pg", matches = "true")
    void inheritsExistingShipsAndAttacksOnPostgres() {
        var source = new DriverManagerDataSource(
                System.getProperty("board.pg.url"),
                System.getProperty("board.pg.user"),
                System.getProperty("board.pg.password"));
        runInheritanceScenario(source);
    }

    private void runInheritanceScenario(DataSource source) {
        Flyway.configure().dataSource(source).target("8").load().migrate();
        var jdbc = new JdbcTemplate(source);

        // Partida 1: con barcos e impactos. Partida 2: vacía.
        jdbc.update("INSERT INTO game(status) VALUES ('PENDING')");
        jdbc.update("INSERT INTO game(status) VALUES ('PENDING')");
        jdbc.update("""
                INSERT INTO ship(game_id, ship_name, length, start_x, start_y, is_horizontal, sunk)
                VALUES (1, 'Destructor', 3, 0, 0, TRUE, FALSE)""");
        jdbc.update("INSERT INTO attack(game_id, x, y, hit) VALUES (1, 0, 0, TRUE)");
        jdbc.update("INSERT INTO attack(game_id, x, y, hit) VALUES (1, 5, 5, FALSE)");

        int gamesBefore = count(jdbc, "game");
        int shipsBefore = count(jdbc, "ship");
        int attacksBefore = count(jdbc, "attack");

        Flyway.configure().dataSource(source).load().migrate(); // aplica V9

        // No se pierde ni se inventa ninguna fila: mismas partidas, barcos e impactos.
        assertThat(count(jdbc, "game")).isEqualTo(gamesBefore).isEqualTo(2);
        assertThat(count(jdbc, "ship")).isEqualTo(shipsBefore).isEqualTo(1);
        assertThat(count(jdbc, "attack")).isEqualTo(attacksBefore).isEqualTo(2);

        // Un tablero por partida, también para la partida vacía (partida 2).
        assertThat(count(jdbc, "board")).isEqualTo(2);
        assertThat(jdbc.queryForList(
                "SELECT game_id FROM board ORDER BY id", Long.class))
                .containsExactly(1L, 2L);

        // Barcos e impactos quedan asociados al tablero de su propia partida.
        assertThat(jdbc.queryForList(
                "SELECT s.board_id FROM ship s JOIN board b ON s.board_id = b.id", Long.class))
                .hasSize(1);
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM ship s JOIN board b ON s.board_id = b.id WHERE s.game_id <> b.game_id",
                Integer.class)).isZero();
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM attack a JOIN board b ON a.board_id = b.id WHERE a.game_id <> b.game_id",
                Integer.class)).isZero();

        // Ninguna FK nula ni huérfanos tras el rellenado.
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ship WHERE board_id IS NULL", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM attack WHERE board_id IS NULL", Integer.class)).isZero();
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM ship s WHERE NOT EXISTS (SELECT 1 FROM board b WHERE b.id = s.board_id)",
                Integer.class)).isZero();

        // Garantía de coherencia: un barco no puede apuntar a otra partida que su tablero.
        assertThatThrownBy(() -> jdbc.update("UPDATE ship SET game_id = 2 WHERE game_id = 1"))
                .isInstanceOf(Exception.class);

        // Unicidad por tablero: un segundo tablero de la partida 1 admite el mismo nombre.
        var insertShip = new SimpleJdbcInsert(source).withTableName("ship")
                .usingColumns("game_id", "board_id", "ship_name", "length", "start_x", "start_y", "is_horizontal", "sunk");
        var insertAttack = new SimpleJdbcInsert(source).withTableName("attack")
                .usingColumns("game_id", "board_id", "x", "y", "hit");

        jdbc.update("INSERT INTO board(game_id) VALUES (1)");
        Long board2 = jdbc.queryForObject(
                "SELECT id FROM board WHERE game_id = 1 ORDER BY id DESC LIMIT 1", Long.class);
        insertShip.execute(Map.of("game_id", 1L, "board_id", board2, "ship_name", "Destructor",
                "length", 2, "start_x", 4, "start_y", 4, "is_horizontal", true, "sunk", false));
        assertThat(count(jdbc, "ship")).isEqualTo(2);

        // ...pero el mismo nombre en el MISMO tablero se rechaza.
        assertThatThrownBy(() -> insertShip.execute(Map.of("game_id", 1L, "board_id", board2,
                        "ship_name", "Destructor", "length", 1, "start_x", 7, "start_y", 7,
                        "is_horizontal", true, "sunk", false)))
                .isInstanceOf(Exception.class);

        // La misma coordenada es válida en tableros distintos...
        insertAttack.execute(Map.of("game_id", 2L, "board_id", 2L, "x", 0, "y", 0, "hit", false));
        assertThat(count(jdbc, "attack")).isEqualTo(3);
        // ...y repetida en el mismo tablero se rechaza (ya existía (0,0) en el tablero 1).
        assertThatThrownBy(() -> insertAttack.execute(Map.of("game_id", 1L, "board_id", 1L,
                "x", 0, "y", 0, "hit", false)))
                .isInstanceOf(Exception.class);
    }

    private int count(JdbcTemplate jdbc, String table) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
    }
}
