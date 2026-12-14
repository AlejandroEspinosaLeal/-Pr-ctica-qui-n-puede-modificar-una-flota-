package es.daw2a.bshipalong.service;

import es.daw2a.bshipalong.domain.AppUser;
import es.daw2a.bshipalong.domain.Board;
import es.daw2a.bshipalong.domain.Game;
import es.daw2a.bshipalong.dto.AttackDTO;
import es.daw2a.bshipalong.dto.CreateGameDTO;
import es.daw2a.bshipalong.dto.GameResponseDTO;
import es.daw2a.bshipalong.dto.PlaceShipDTO;
import es.daw2a.bshipalong.repository.AppUserRepository;
import es.daw2a.bshipalong.repository.AttackRepository;
import es.daw2a.bshipalong.repository.BoardRepository;
import es.daw2a.bshipalong.repository.GameRepository;
import es.daw2a.bshipalong.repository.ShipRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Transactional
class GamePlayerAssociationTest {
    @Autowired GameService service;
    @Autowired AppUserRepository users;
    @Autowired GameRepository games;
    @Autowired BoardRepository boards;
    @Autowired ShipRepository ships;
    @Autowired AttackRepository attacks;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private AppUser player(String username) {
        return users.save(new AppUser(username));
    }

    private void authenticate(String username) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(username, null, List.of()));
    }

    private Long createGame(String username) {
        authenticate(username);
        return service.createGame(new CreateGameDTO(8)).id();
    }

    private PlaceShipDTO ship(String name, int x, int y) {
        return new PlaceShipDTO(name, 1, x, y, true);
    }

    @Test
    void joinAssignsSecondBoardAndRejectsDuplicateOrFullGame() {
        player("alice");
        player("bob");
        player("carol");
        Long gameId = createGame("alice");

        authenticate("bob");
        service.joinGame(gameId, "bob");

        var gameBoards = boards.findByGame_IdOrderByIdAsc(gameId);
        assertThat(gameBoards).hasSize(2);
        assertThat(gameBoards).extracting(board -> board.getPlayer().getUsername())
                .containsExactly("alice", "bob");

        assertThatThrownBy(() -> service.joinGame(gameId, "bob"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Already joined this game");
        authenticate("carol");
        assertThatThrownBy(() -> service.joinGame(gameId, "carol"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Game is full");
    }

    @Test
    void playersPlaceSameShipOnDifferentBoardsWithoutCollision() {
        player("alice");
        player("bob");
        Long gameId = createGame("alice");
        authenticate("bob");
        service.joinGame(gameId, "bob");

        authenticate("alice");
        service.placeShip(gameId, ship("Destructor", 0, 0));
        authenticate("bob");
        service.placeShip(gameId, ship("Destructor", 0, 0));

        var storedShips = ships.findByGame_Id(gameId);
        assertThat(storedShips).hasSize(2);
        assertThat(storedShips).extracting(s -> s.getBoard().getId()).doesNotHaveDuplicates();
        assertThat(storedShips).allSatisfy(s -> {
            assertThat(s.getShipName()).isEqualTo("Destructor");
            assertThat(s.getStartX()).isZero();
            assertThat(s.getStartY()).isZero();
        });
    }

    @Test
    void attackHitsOpponentBoardAndNotOwnBoard() {
        player("alice");
        player("bob");
        Long gameId = createGame("alice");
        authenticate("bob");
        service.joinGame(gameId, "bob");
        authenticate("alice");
        service.placeShip(gameId, ship("Alice", 4, 4));
        authenticate("bob");
        service.placeShip(gameId, ship("Bob", 0, 0));
        service.ready(gameId);

        authenticate("alice");
        service.ready(gameId);
        var response = service.attack(gameId, new AttackDTO(0, 0));

        Board aliceBoard = boards.findByGame_IdOrderByIdAsc(gameId).get(0);
        Board bobBoard = boards.findByGame_IdOrderByIdAsc(gameId).get(1);
        assertThat(attacks.findByGame_Id(gameId)).singleElement().satisfies(attack -> {
            assertThat(attack.getBoard().getId()).isEqualTo(bobBoard.getId());
            assertThat(attack.getBoard().getId()).isNotEqualTo(aliceBoard.getId());
            assertThat(attack.isHit()).isTrue();
        });
        assertThat(response.ships()).anyMatch(s -> s.shipName().equals("Alice") && !s.sunk());
        assertThat(response.ships()).noneMatch(s -> s.shipName().equals("Bob"));
        assertThat(ships.findByGame_Id(gameId)).anyMatch(s -> s.getShipName().equals("Bob") && s.isSunk());
    }

    @Test
    void responseOmitsOpponentFleet() {
        player("alice");
        player("bob");
        Long gameId = createGame("alice");
        authenticate("bob");
        service.joinGame(gameId, "bob");
        authenticate("alice");
        service.placeShip(gameId, ship("Alice", 1, 1));
        authenticate("bob");
        service.placeShip(gameId, ship("Bob", 2, 2));

        authenticate("alice");
        var response = service.getGame(gameId);
        var own = response.ships().stream().filter(s -> s.shipName().equals("Alice")).findFirst().orElseThrow();

        assertThat(own.startX()).isEqualTo(1);
        assertThat(own.startY()).isEqualTo(1);
        assertThat(own.length()).isEqualTo(1);
        assertThat(own.isHorizontal()).isTrue();
        assertThat(response.ships()).noneMatch(s -> s.shipName().equals("Bob"));
    }

    @Test
    void legacySingleBoardGameKeepsAnonymousBehaviour() {
        Game game = games.save(new Game(8));
        Board legacyBoard = boards.save(new Board(game));

        service.placeShip(game.getId(), ship("Legacy", 3, 3));
        GameResponseDTO response = service.attack(game.getId(), new AttackDTO(3, 3));

        assertThat(boards.findByGame_IdOrderByIdAsc(game.getId())).containsExactly(legacyBoard);
        assertThat(legacyBoard.getPlayer()).isNull();
        assertThat(response.ships()).singleElement().satisfies(s -> {
            assertThat(s.startX()).isEqualTo(3);
            assertThat(s.startY()).isEqualTo(3);
            assertThat(s.length()).isEqualTo(1);
            assertThat(s.isHorizontal()).isTrue();
            assertThat(s.sunk()).isTrue();
        });
    }
}
