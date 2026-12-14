package es.daw2a.bshipalong.repository;

import es.daw2a.bshipalong.domain.Attack;
import es.daw2a.bshipalong.domain.Board;
import es.daw2a.bshipalong.domain.Game;
import es.daw2a.bshipalong.domain.Ship;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Comprobaciones nuevas del corte de tableros (plan 14c, corte B mínimo):
 * las restricciones de V4 pasan de por partida a por tablero.
 */
@SpringBootTest
@Transactional
class BoardUniquenessTest {
    @Autowired GameRepository games;
    @Autowired BoardRepository boards;
    @Autowired ShipRepository ships;
    @Autowired AttackRepository attacks;

    private Game game() {
        Game game = games.save(new Game(10));
        boards.save(new Board(game));
        return game;
    }

    private Ship ship(Game game, Board board, String name) {
        return Ship.builder()
                .game(game).board(board)
                .shipName(name).length(1)
                .startX(0).startY(0).isHorizontal(true).sunk(false)
                .build();
    }

    private Attack attack(Game game, Board board, int x, int y) {
        return Attack.builder()
                .game(game).board(board)
                .x(x).y(y).hit(false)
                .build();
    }

    @Test
    void twoBoardsOfSameGameAcceptSameShipName() {
        Game game = game();
        Board board1 = boards.save(new Board(game));
        Board board2 = boards.save(new Board(game));

        ships.saveAndFlush(ship(game, board1, "A"));
        ships.saveAndFlush(ship(game, board2, "A"));

        assertThat(ships.findByGame_Id(game.getId()))
                .extracting(Ship::getBoard)
                .containsExactlyInAnyOrder(board1, board2);
    }

    @Test
    void duplicateShipNameInSameBoardIsRejected() {
        Game game = game();
        Board board1 = boards.save(new Board(game));

        ships.saveAndFlush(ship(game, board1, "A"));

        assertThatThrownBy(() -> ships.saveAndFlush(ship(game, board1, "A")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void twoBoardsOfSameGameAcceptSamePoint() {
        Game game = game();
        Board board1 = boards.save(new Board(game));
        Board board2 = boards.save(new Board(game));

        attacks.saveAndFlush(attack(game, board1, 0, 0));
        attacks.saveAndFlush(attack(game, board2, 0, 0));

        assertThat(attacks.findByGame_Id(game.getId())).hasSize(2);
    }

    @Test
    void duplicatePointInSameBoardIsRejected() {
        Game game = game();
        Board board1 = boards.save(new Board(game));

        attacks.saveAndFlush(attack(game, board1, 2, 3));

        assertThatThrownBy(() -> attacks.saveAndFlush(attack(game, board1, 2, 3)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void shipCannotPointToAnotherGamesBoard() {
        Game game1 = game();
        Game game2 = game();
        Board board2 = boards.findFirstByGame_Id(game2.getId()).orElseThrow();

        assertThatThrownBy(() -> ships.saveAndFlush(ship(game1, board2, "A")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
