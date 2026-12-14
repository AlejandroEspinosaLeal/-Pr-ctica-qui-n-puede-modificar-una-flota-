package es.daw2a.bshipalong.domain;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Transactional
class GamePersistenceTest {
    @Autowired EntityManager em;

    private Game game() {
        Game game = new Game(8);
        em.persist(game);
        // Cada partida de este test tiene también su tablero heredado (modelo V9).
        em.persist(new Board(game));
        return game;
    }

    private Board boardOf(Game game) {
        return em.createQuery("select b from Board b where b.game = :game", Board.class)
                .setParameter("game", game)
                .getSingleResult();
    }

    private Ship ship(Game game, String name) {
        Ship ship = new Ship();
        ship.setGame(game);
        ship.setBoard(boardOf(game));
        ship.setShipName(name);
        ship.setLength(1);
        ship.setStartX(0);
        ship.setStartY(0);
        ship.setHorizontal(true);
        ship.setSunk(false);
        game.addShip(ship);
        return ship;
    }

    private Attack attack(Game game, int x, int y) {
        Attack attack = new Attack();
        attack.setGame(game);
        attack.setBoard(boardOf(game));
        attack.setX(x);
        attack.setY(y);
        attack.setHit(false);
        return attack;
    }

    @Test void relationSurvivesFlushAndClear() {
        Game game = game();
        Ship ship = ship(game, "A");
        em.persist(ship);
        em.flush();
        Long gameId = game.getId();
        Long shipId = ship.getId();
        em.clear();

        Ship loaded = em.find(Ship.class, shipId);
        assertThat(loaded.getGame().getId()).isEqualTo(gameId);
        assertThat(em.find(Game.class, gameId).getShips())
                .extracting(Ship::getShipName).containsExactly("A");
    }

    @Test void cancellingKeepsRelatedRows() {
        Game game = game();
        Ship ship = ship(game, "A");
        em.persist(ship);
        Attack attack = attack(game, 0, 0);
        em.persist(attack);
        em.flush();
        Long gameId = game.getId();
        Long shipId = ship.getId();
        Long attackId = attack.getId();

        game.cancel();
        em.flush();
        em.clear();

        assertThat(em.find(Game.class, gameId).isActive()).isFalse();
        assertThat(em.find(Ship.class, shipId)).isNotNull();
        assertThat(em.find(Attack.class, attackId)).isNotNull();
    }

    @Test void repeatedNameInSameGameIsRejected() {
        Game game = game();
        em.persist(ship(game, "A"));
        em.flush();

        assertThatThrownBy(() -> {
            em.persist(ship(game, "A"));
            em.flush();
        }).isInstanceOf(jakarta.persistence.PersistenceException.class);
    }

    @Test void sameNameInDifferentGamesIsAllowed() {
        em.persist(ship(game(), "A"));
        em.persist(ship(game(), "A"));
        em.flush();
        em.clear();

        Long count = em.createQuery(
                        "select count(s) from Ship s where s.shipName = :name", Long.class)
                .setParameter("name", "A").getSingleResult();
        assertThat(count).isEqualTo(2L);
    }

    @Test void repeatedPointInSameGameIsRejected() {
        Game game = game();
        em.persist(attack(game, 2, 3));
        em.flush();

        assertThatThrownBy(() -> {
            em.persist(attack(game, 2, 3));
            em.flush();
        }).isInstanceOf(jakarta.persistence.PersistenceException.class);
    }

    @Test void samePointInDifferentGamesIsAllowed() {
        em.persist(attack(game(), 2, 3));
        em.persist(attack(game(), 2, 3));
        em.flush();
        em.clear();

        Long count = em.createQuery(
                        "select count(a) from Attack a where a.x = :x and a.y = :y", Long.class)
                .setParameter("x", 2).setParameter("y", 3).getSingleResult();
        assertThat(count).isEqualTo(2L);
    }

}