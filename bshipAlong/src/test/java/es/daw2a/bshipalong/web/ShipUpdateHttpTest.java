package es.daw2a.bshipalong.web;

import es.daw2a.bshipalong.domain.Game;
import es.daw2a.bshipalong.domain.Board;
import es.daw2a.bshipalong.domain.Ship;
import es.daw2a.bshipalong.repository.GameRepository;
import es.daw2a.bshipalong.repository.BoardRepository;
import es.daw2a.bshipalong.repository.AppRoleRepository;
import es.daw2a.bshipalong.repository.AppUserRepository;
import es.daw2a.bshipalong.repository.ShipRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ShipUpdateHttpTest {
    @Autowired MockMvc mvc;
    @Autowired es.daw2a.bshipalong.security.AccessTokenService tokens;
    @Autowired ShipRepository ships;
    @Autowired AppUserRepository users;
    @Autowired AppRoleRepository roles;
    @Autowired PasswordEncoder encoder;
    @Autowired GameRepository games;
    @Autowired BoardRepository boards;

    // Fixture: el token solo vale con una cuenta persistida, válida y con hash.
    private String token(String... roleNames) throws Exception {
        TestAccounts.ensureAccount(users, roles, encoder, "regression", roleNames);
        return tokens.issue("regression");
    }

    private String create() throws Exception {
        return mvc.perform(post("/api/games").header("Authorization", "Bearer " + token()).contentType("application/json")
                        .content("{\"boardSize\":8}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getHeader("Location");
    }

    private void place(String game, String name, int length, int x, int y, boolean horizontal)
            throws Exception {
        mvc.perform(post(game + "/ships").header("Authorization", "Bearer " + token()).contentType("application/json").content("""
                        {"shipName":"%s","length":%d,"startX":%d,"startY":%d,"isHorizontal":%s}
                        """.formatted(name, length, x, y, horizontal)))
                .andExpect(status().isCreated());
    }

    private void joinOpponentAndPlaceShip(String game) throws Exception {
        TestAccounts.ensureAccount(users, roles, encoder, "regression-opponent");
        String opponent = tokens.issue("regression-opponent");
        mvc.perform(post(game + "/join").header("Authorization", "Bearer " + opponent))
                .andExpect(status().isOk());
        mvc.perform(post(game + "/ships").header("Authorization", "Bearer " + opponent)
                        .contentType("application/json").content("""
                        {"shipName":"Opponent","length":1,"startX":7,"startY":7,"isHorizontal":true}
                        """))
                .andExpect(status().isCreated());
    }

    private Long shipId(String game) {
        Long gameId = Long.parseLong(game.substring(game.lastIndexOf('/') + 1));
        return ships.findByGame_Id(gameId).getFirst().getId();
    }

    @Test void putAndPatchThroughHttp() throws Exception {
        String game = create();
        place(game, "A", 2, 0, 0, true);
        Long shipId = shipId(game);

        mvc.perform(put(game + "/ships/" + shipId).header("Authorization", "Bearer " + token()).contentType("application/json").content("""
                        {"shipName":"B","length":3,"startX":2,"startY":2,"isHorizontal":false}
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ships[0].shipName").value("B"))
                .andExpect(jsonPath("$.ships[0].startY").value(2));

        mvc.perform(patch(game + "/ships/" + shipId).header("Authorization", "Bearer " + token()).contentType("application/json")
                        .content("{\"startY\":3}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ships[0].startY").value(3))
                .andExpect(jsonPath("$.ships[0].shipName").value("B"));
    }

    @Test void editAfterAttackReturns409ThroughHttp() throws Exception {
        String game = create();
        place(game, "A", 2, 0, 0, true);
        place(game, "B", 1, 4, 4, false);
        joinOpponentAndPlaceShip(game);
        Long shipId = shipId(game);
        mvc.perform(post(game + "/ready").header("Authorization", "Bearer " + token())).andExpect(status().isOk());
        mvc.perform(post(game + "/ready").header("Authorization", "Bearer " + tokens.issue("regression-opponent")))
                .andExpect(status().isOk());

        mvc.perform(post(game + "/attacks").header("Authorization", "Bearer " + token()).contentType("application/json")
                        .content("{\"x\":7,\"y\":7}"))
                .andExpect(status().isCreated());

        mvc.perform(put(game + "/ships/" + shipId).header("Authorization", "Bearer " + token()).contentType("application/json").content("""
                        {"shipName":"A","length":2,"startX":0,"startY":1,"isHorizontal":true}
                        """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("CONFLICT"));
    }

    @Test void outOfRangePatchReturns400AndKeepsShip() throws Exception {
        String game = create();
        place(game, "A", 2, 0, 0, true);
        Long shipId = shipId(game);

        mvc.perform(patch(game + "/ships/" + shipId).header("Authorization", "Bearer " + token()).contentType("application/json")
                        .content("{\"shipName\":\"B\",\"startX\":4294967296}"))
                .andExpect(status().isBadRequest());
        // La lectura del detalle de una partida con jugadores exige formar parte
        // de ella: el anónimo ya no recibe la flota.
        mvc.perform(get(game).header("Authorization", "Bearer " + token())).andExpect(status().isOk())
                .andExpect(jsonPath("$.ships[0].shipName").value("A"))
                .andExpect(jsonPath("$.ships[0].startX").value(0));
    }
    // Ambos métodos deben rechazar tanto al rival como a quien no participa.
    @Test void nonOwnersCannotUpdateShip() throws Exception {
        String game = create();
        place(game, "A", 2, 0, 0, true);
        Long id = shipId(game);
        joinOpponentAndPlaceShip(game);
        TestAccounts.ensureAccount(users, roles, encoder, "outsider");
        for (String username : new String[]{"regression-opponent", "outsider"}) {
            String authorization = "Bearer " + tokens.issue(username);
            mvc.perform(put(game + "/ships/" + id).header("Authorization", authorization)
                            .contentType("application/json").content("""
                            {"shipName":"Changed","length":1,"startX":2,"startY":2,"isHorizontal":false}
                            """))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.error").value("FORBIDDEN"));
            mvc.perform(patch(game + "/ships/" + id).header("Authorization", authorization)
                            .contentType("application/json").content("{\"shipName\":\"Changed\"}"))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.error").value("FORBIDDEN"));
        }
        // La comprobación de persistencia no depende de la respuesta enmascarada.
        Ship stored = ships.findById(id).orElseThrow();
        assertThat(stored.getShipName()).isEqualTo("A");
        assertThat(stored.getLength()).isEqualTo(2);
        assertThat(stored.getStartX()).isZero();
        assertThat(stored.getStartY()).isZero();
        assertThat(stored.isHorizontal()).isTrue();
    }

    // Un tablero anterior a V10 no tiene dueño y no admite ediciones ni nuevos jugadores.
    @Test void legacyBoardRejectsUpdatesAndJoining() throws Exception {
        Game game = games.save(new Game(8));
        Board board = boards.save(new Board(game));
        Ship ship = ships.save(Ship.builder().game(game).board(board).shipName("Legacy")
                .length(1).startX(0).startY(0).isHorizontal(true).sunk(false).build());
        String path = "/api/games/" + game.getId();
        String authorization = "Bearer " + token();
        mvc.perform(put(path + "/ships/" + ship.getId()).header("Authorization", authorization)
                        .contentType("application/json").content("""
                        {"shipName":"Changed","length":1,"startX":1,"startY":1,"isHorizontal":true}
                        """))
                .andExpect(status().isForbidden());
        mvc.perform(patch(path + "/ships/" + ship.getId()).header("Authorization", authorization)
                        .contentType("application/json").content("{\"shipName\":\"Changed\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(post(path + "/join").header("Authorization", authorization))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Cannot join a game with an unowned legacy board"));
        assertThat(ships.findById(ship.getId()).orElseThrow().getShipName()).isEqualTo("Legacy");
        assertThat(boards.findByGame_IdOrderByIdAsc(game.getId())).hasSize(1);
    }

}
