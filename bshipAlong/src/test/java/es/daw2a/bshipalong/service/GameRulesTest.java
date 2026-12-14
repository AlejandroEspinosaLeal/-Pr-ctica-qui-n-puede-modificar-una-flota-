package es.daw2a.bshipalong.service;

import es.daw2a.bshipalong.domain.*;
import es.daw2a.bshipalong.domain.exceptions.GameNotFoundException;
import es.daw2a.bshipalong.dto.*;
import es.daw2a.bshipalong.repository.GameRepository;
import es.daw2a.bshipalong.repository.ShipRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest @Transactional
class GameRulesTest {
    @Autowired GameService service;
    @Autowired GameRepository repository;
    @Autowired ShipRepository ships;

    private Long game() { return service.createGame(new CreateGameDTO(8)).id(); }
    private PlaceShipDTO ship(String name, int length, int x, int y, boolean horizontal) {
        return new PlaceShipDTO(name, length, x, y, horizontal);
    }
    @Test void placesShipOnGame() {
        Long id = game();
        var result = service.placeShip(id, ship("A", 2, 0, 0, true));
        assertThat(result.ships()).hasSize(1);
        assertThat(result.ships().getFirst().shipName()).isEqualTo("A");
        assertThat(ships.findByGame_Id(id)).hasSize(1);

        var stored = ships.findByGame_Id(id);
        assertThat(stored).hasSize(1);
        assertThat(stored.getFirst().getGame().getId()).isEqualTo(id);
    }

    @Test void firstShipStartsGame() {
        Long id = game();
        var result = service.placeShip(id, ship("A", 2, 0, 0, true));
        assertThat(result.status()).isEqualTo("IN_PROGRESS");
        assertThat(service.getGame(id).status()).isEqualTo("IN_PROGRESS");
    }

    @Test void rejectsShipOutsideBoard() {
        Long id = game();
        assertThatThrownBy(() -> service.placeShip(id, ship("A", 2, 7, 0, true)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.placeShip(id, ship("B", 2, 0, 7, false)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.placeShip(id, ship("C", 1, 0, 8, true)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.placeShip(id, ship("D", 1, 8, 0, false)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test void rejectsRepeatedShipName() {
        Long id = game();
        service.placeShip(id, ship("A", 2, 0, 0, true));
        assertThatThrownBy(() -> service.placeShip(id, ship("A", 2, 0, 2, true)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Ship name already used");
    }

    @Test void rejectsOverlappingShips() {
        Long id = game();
        service.placeShip(id, ship("A", 3, 0, 1, true));
        assertThatThrownBy(() -> service.placeShip(id, ship("B", 3, 1, 0, false)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Ships cannot overlap");
    }

    @Test void cannotAttackPendingGame() {
        Long id = game();
        assertThatThrownBy(() -> service.attack(id, new AttackDTO(0, 0)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Game is not in progress");
    }

    @Test void recordsWaterAndHit() {
        Long id = game();
        service.placeShip(id, ship("A", 2, 0, 0, true));
        var water = service.attack(id, new AttackDTO(7, 7));
        assertThat(water.attacks()).hasSize(1);
        assertThat(water.attacks().getFirst().hit()).isFalse();
        var hit = service.attack(id, new AttackDTO(0, 0));
        assertThat(hit.attacks()).anyMatch(a -> a.x() == 0 && a.y() == 0 && a.hit());
    }

    @Test void rejectsRepeatedAttack() {
        Long id = game();
        service.placeShip(id, ship("A", 2, 0, 0, true));
        service.attack(id, new AttackDTO(7, 7));
        assertThatThrownBy(() -> service.attack(id, new AttackDTO(7, 7)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Position already attacked");
    }

    @Test void sinksOnlyWhenAllCellsAreHit() {
        Long id = game();
        service.placeShip(id, ship("A", 2, 0, 0, true));
        service.placeShip(id, ship("B", 1, 4, 4, false));
        var first = service.attack(id, new AttackDTO(0, 0));
        assertThat(first.ships()).noneMatch(GameResponseDTO.ShipDTO::sunk);
        var second = service.attack(id, new AttackDTO(1, 0));
        assertThat(second.ships()).anyMatch(s -> s.shipName().equals("A") && s.sunk());
        assertThat(second.status()).isEqualTo("IN_PROGRESS");
    }

    @Test void winsWhenFleetIsSunk() {
        Long id = game();
        service.placeShip(id, ship("A", 1, 0, 0, true));
        assertThat(service.attack(id, new AttackDTO(0, 0)).status()).isEqualTo("WON");
    }

    @Test void cannotPlaceShipAfterVictory() {
        Long id = game();
        service.placeShip(id, ship("A", 1, 0, 0, true));
        service.attack(id, new AttackDTO(0, 0));
        assertThatThrownBy(() -> service.placeShip(id, ship("B", 1, 4, 4, true)))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test void cancellationKeepsHistoryAndHidesGame() {
        Long id = game();
        service.cancelGame(id);
        Game stored = repository.findById(id).orElseThrow();
        assertThat(stored.isActive()).isFalse();
        assertThat(stored.getStatus()).isEqualTo(GameStatus.CANCELLED);
        assertThat(stored.getCancelledAt()).isNotNull();
        assertThat(service.listGames(null, 0, 20).content())
                .noneMatch(g -> g.id().equals(id));
        assertThatThrownBy(() -> service.getGame(id)).isInstanceOf(GameNotFoundException.class);
    }

    @Test void canCancelInProgressButNotWon() {
        Long active = game();
        service.placeShip(active, ship("A", 2, 0, 0, true));
        service.cancelGame(active);
        assertThat(repository.findById(active).orElseThrow().isActive()).isFalse();
        Long won = game();
        service.placeShip(won, ship("A", 1, 0, 0, true));
        service.attack(won, new AttackDTO(0, 0));
        assertThatThrownBy(() -> service.cancelGame(won)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> service.attack(won, new AttackDTO(1, 1)))
                .isInstanceOf(IllegalStateException.class);
    }
}