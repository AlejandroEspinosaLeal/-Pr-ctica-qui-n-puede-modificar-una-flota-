package es.daw2a.bshipalong.web;

import es.daw2a.bshipalong.repository.AppRoleRepository;
import es.daw2a.bshipalong.repository.AppUserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Contrato de privacidad (opción 3): en una partida con jugadores, quien no
// participa no recibe flota ni ataques, aunque el endpoint sea público.
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class GamePrivacyHttpTest {
    @Autowired MockMvc mvc;
    @Autowired es.daw2a.bshipalong.security.AccessTokenService tokens;
    @Autowired AppUserRepository users;
    @Autowired AppRoleRepository roles;
    @Autowired PasswordEncoder encoder;

    private String token(String username) throws Exception {
        TestAccounts.ensureAccount(users, roles, encoder, username);
        return tokens.issue(username);
    }

    private String create(String tokenValue) throws Exception {
        return mvc.perform(post("/api/games")
                        .header("Authorization", "Bearer " + tokenValue)
                        .contentType("application/json")
                        .content("{\"boardSize\":8}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", startsWith("/api/games/")))
                .andReturn().getResponse().getHeader("Location");
    }

    private void place(String game, String tokenValue, String name, int x, int y) throws Exception {
        mvc.perform(post(game + "/ships")
                        .header("Authorization", "Bearer " + tokenValue)
                        .contentType("application/json")
                        .content("""
                                {"shipName":"%s","length":1,"startX":%d,"startY":%d,"isHorizontal":true}
                                """.formatted(name, x, y)))
                .andExpect(status().isCreated());
    }

    @Test
    void anonymousDetailOfPlayerGameHidesFleetAndAttacks() throws Exception {
        // La flota existe: una lista vacía no debe confundirse con una partida sin barcos.
        String owner = token("privacy-owner");
        String game = create(owner);
        place(game, owner, "Owner", 0, 0);

        mvc.perform(get(game))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ships").isArray())
                .andExpect(jsonPath("$.ships", hasSize(0)))
                .andExpect(jsonPath("$.attacks").isArray())
                .andExpect(jsonPath("$.attacks", hasSize(0)));
    }

    @Test
    void anonymousListOfPlayerGamesHidesFleet() throws Exception {
        // El listado público debe aplicar la misma privacidad que el detalle.
        String owner = token("privacy-list-owner");
        String game = create(owner);
        place(game, owner, "Owner", 1, 1);

        mvc.perform(get("/api/games"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(Long.parseLong(game.substring(game.lastIndexOf('/') + 1))))
                .andExpect(jsonPath("$.content[0].ships", hasSize(0)))
                .andExpect(jsonPath("$.content[0].attacks", hasSize(0)));
    }

    @Test
    void authenticatedNonParticipantGetsNoFleet() throws Exception {
        // Tener una cuenta no convierte al solicitante en participante.
        String owner = token("privacy-owner-2");
        String outsider = token("privacy-outsider");
        String game = create(owner);
        place(game, owner, "Owner", 2, 2);

        mvc.perform(get(game).header("Authorization", "Bearer " + outsider))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ships", hasSize(0)))
                .andExpect(jsonPath("$.attacks", hasSize(0)));
    }

    @Test
    void participantStillSeesOwnFleetAndAttacks() throws Exception {
        // Un impacto hunde el único barco rival; su objeto sigue siendo privado.
        String owner = token("privacy-owner-3");
        String opponent = token("privacy-opponent");
        String game = create(owner);
        place(game, owner, "Owner", 3, 3);

        mvc.perform(post(game + "/join").header("Authorization", "Bearer " + owner))
                .andExpect(status().isConflict());
        mvc.perform(post(game + "/join").header("Authorization", "Bearer " + opponent))
                .andExpect(status().isOk());
        place(game, opponent, "Opponent", 6, 6);
        mvc.perform(post(game + "/ready").header("Authorization", "Bearer " + owner)).andExpect(status().isOk());
        mvc.perform(post(game + "/ready").header("Authorization", "Bearer " + opponent)).andExpect(status().isOk());
        mvc.perform(post(game + "/attacks")
                        .header("Authorization", "Bearer " + owner)
                        .contentType("application/json")
                        .content("{\"x\":6,\"y\":6}"))
                .andExpect(status().isCreated());

        mvc.perform(get(game).header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("WON"))
                .andExpect(jsonPath("$.ships", hasSize(1)))
                .andExpect(jsonPath("$.attacks", hasSize(1)))
                .andExpect(jsonPath("$.ships[0].shipName").value("Owner"));
        mvc.perform(get(game).header("Authorization", "Bearer " + opponent))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ships", hasSize(1)))
                .andExpect(jsonPath("$.ships[0].shipName").value("Opponent"));
    }
}
