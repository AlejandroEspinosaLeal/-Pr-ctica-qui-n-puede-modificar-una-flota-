package es.daw2a.bshipalong.service;

import es.daw2a.bshipalong.domain.Ship;
import es.daw2a.bshipalong.domain.AppUser;
import es.daw2a.bshipalong.repository.AppUserRepository;
import org.junit.jupiter.api.AfterEach;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import java.util.List;
import es.daw2a.bshipalong.dto.CreateGameDTO;
import es.daw2a.bshipalong.dto.GameResponseDTO;
import es.daw2a.bshipalong.dto.PlaceShipDTO;
import es.daw2a.bshipalong.repository.ShipRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Transactional
class ShipUpdateRulesTest {
    @Autowired GameService service;
    @Autowired ShipRepository ships;
    @Autowired ObjectMapper mapper;
    @Autowired AppUserRepository users;

    // Las reglas de edición se prueban como dueño autenticado del tablero.
    @AfterEach void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    private Long game() {
        users.save(new AppUser("ship-owner"));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("ship-owner", null, List.of()));
        return service.createGame(new CreateGameDTO(8)).id();
    }

    private Long place(Long gameId, String name, int length, int x, int y, boolean horizontal) {
        service.placeShip(gameId, new PlaceShipDTO(name, length, x, y, horizontal));
        return ships.findByGame_Id(gameId).stream()
                .filter(s -> s.getShipName().equals(name))
                .findFirst().orElseThrow().getId();
    }

    private GameResponseDTO.ShipDTO ship(GameResponseDTO response, Long id) {
        return response.ships().stream()
                .filter(s -> s.id().equals(id))
                .findFirst().orElseThrow();
    }

    private JsonNode json(String text) {
        return mapper.readTree(text);
    }

    @Test void putReplacesAllEditableFields() {
        Long gameId = game();
        Long shipId = place(gameId, "A", 2, 0, 0, true);

        var result = service.replaceShip(gameId, shipId,
                new PlaceShipDTO("B", 3, 2, 2, false));

        var updated = ship(result, shipId);
        assertThat(updated.shipName()).isEqualTo("B");
        assertThat(updated.length()).isEqualTo(3);
        assertThat(updated.startX()).isEqualTo(2);
        assertThat(updated.startY()).isEqualTo(2);
        assertThat(updated.isHorizontal()).isFalse();

        Ship stored = ships.findById(shipId).orElseThrow();
        assertThat(stored.getShipName()).isEqualTo("B");
        assertThat(stored.getLength()).isEqualTo(3);
    }

    @Test void patchChangesOnlyProvidedFields() {
        Long gameId = game();
        Long shipId = place(gameId, "A", 2, 0, 0, true);

        var result = service.patchShip(gameId, shipId, json("{\"shipName\":\"B\"}"));

        var updated = ship(result, shipId);
        assertThat(updated.shipName()).isEqualTo("B");
        assertThat(updated.length()).isEqualTo(2);
        assertThat(updated.startX()).isZero();
        assertThat(updated.startY()).isZero();
        assertThat(updated.isHorizontal()).isTrue();
    }

    @Test void patchIsIdempotent() {
        Long gameId = game();
        Long shipId = place(gameId, "A", 2, 0, 0, true);

        service.patchShip(gameId, shipId, json("{\"shipName\":\"B\"}"));
        var result = service.patchShip(gameId, shipId, json("{\"shipName\":\"B\"}"));

        assertThat(ship(result, shipId).shipName()).isEqualTo("B");
        assertThat(ships.findByGame_Id(gameId)).hasSize(1);
    }

    @Test void rejectsEditAfterFirstAttack() {
        Long gameId = game();
        Long shipId = place(gameId, "A", 2, 0, 0, true);
        place(gameId, "B", 1, 4, 4, false);
        users.save(new AppUser("ship-opponent"));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("ship-opponent", null, List.of()));
        service.joinGame(gameId, "ship-opponent");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("ship-owner", null, List.of()));
        service.ready(gameId);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("ship-opponent", null, List.of()));
        service.placeShip(gameId, new PlaceShipDTO("Opponent", 1, 7, 7, true));
        service.ready(gameId);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("ship-owner", null, List.of()));
        service.attack(gameId, new es.daw2a.bshipalong.dto.AttackDTO(6, 6));

        assertThatThrownBy(() -> service.replaceShip(gameId, shipId,
                new PlaceShipDTO("A", 2, 0, 1, true)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Confirmed fleet cannot be changed");
        assertThatThrownBy(() -> service.patchShip(gameId, shipId,
                json("{\"startY\":1}")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Confirmed fleet cannot be changed");
    }

    @Test void rejectsOverlapButAllowsOwnPosition() {
        Long gameId = game();
        Long shipId = place(gameId, "A", 2, 0, 0, true);
        place(gameId, "B", 2, 4, 4, true);

        service.replaceShip(gameId, shipId, new PlaceShipDTO("A", 2, 0, 0, true));

        assertThatThrownBy(() -> service.replaceShip(gameId, shipId,
                new PlaceShipDTO("A", 2, 4, 4, true)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Ships cannot overlap");
    }

    @Test void rejectsDuplicateNameButAllowsOwnName() {
        Long gameId = game();
        Long shipId = place(gameId, "A", 2, 0, 0, true);
        place(gameId, "B", 2, 4, 4, true);

        service.replaceShip(gameId, shipId, new PlaceShipDTO("A", 2, 0, 0, true));

        assertThatThrownBy(() -> service.replaceShip(gameId, shipId,
                new PlaceShipDTO("B", 2, 0, 0, true)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Ship name already used");
    }

    @Test void patchRejectsNullUnknownAndEmptyFields() {
        Long gameId = game();
        Long shipId = place(gameId, "A", 2, 0, 0, true);

        assertThatThrownBy(() -> service.patchShip(gameId, shipId,
                json("{\"length\":null}")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("length must not be null");
        assertThatThrownBy(() -> service.patchShip(gameId, shipId,
                json("{\"id\":99}")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Field not editable: id");
        assertThatThrownBy(() -> service.patchShip(gameId, shipId, json("{}")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("No editable fields provided");
    }

    @Test void rejectsOutOfRangeIntegerWithoutChangingShip() {
        Long gameId = game();
        Long shipId = place(gameId, "A", 2, 0, 0, true);

        assertThatThrownBy(() -> service.patchShip(gameId, shipId,
                json("{\"shipName\":\"B\",\"startX\":4294967296}")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("startX is outside the integer range");
        Ship stored = ships.findById(shipId).orElseThrow();
        assertThat(stored.getShipName()).isEqualTo("A");
        assertThat(stored.getStartX()).isZero();
    }
}
