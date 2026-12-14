package es.daw2a.bshipalong.web;

import es.daw2a.bshipalong.repository.AppRoleRepository;
import es.daw2a.bshipalong.repository.AppUserRepository;
import es.daw2a.bshipalong.security.AccessTokenService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MultiplayerClosureHttpTest {
    @Autowired MockMvc mvc;
    @Autowired AccessTokenService tokens;
    @Autowired AppUserRepository users;
    @Autowired AppRoleRepository roles;
    @Autowired PasswordEncoder encoder;
    @Autowired ObjectMapper mapper;
    @Autowired EntityManager entityManager;

    private String auth(String user) {
        TestAccounts.ensureAccount(users, roles, encoder, user);
        return "Bearer " + tokens.issue(user);
    }

    private void postShip(String game, String auth, String name, int x, int length) throws Exception {
        mvc.perform(post(game + "/ships").header("Authorization", auth).contentType("application/json")
                .content("""
                    {"shipName":"%s","length":%d,"startX":%d,"startY":0,"isHorizontal":true}
                    """.formatted(name, length, x))).andExpect(status().isCreated());
    }

    private org.springframework.test.web.servlet.ResultActions shot(String game, String auth, int x, int y)
            throws Exception {
        return mvc.perform(post(game + "/attacks").header("Authorization", auth)
                .contentType("application/json").content("{\"x\":" + x + ",\"y\":" + y + "}"));
    }

    @Test
    void twoPlayersConfirmAlternateAndKeepFleetsPrivateThroughVictory() throws Exception {
        String alice = auth("closure-alice"), bob = auth("closure-bob"), outsider = auth("closure-outsider");
        var created = mvc.perform(post("/api/games").header("Authorization", alice)
                .contentType("application/json").content("{\"boardSize\":8}"))
                .andExpect(status().isCreated()).andReturn().getResponse();
        String game = created.getHeader("Location");
        long aliceBoard = mapper.readTree(created.getContentAsString()).get("ownBoardId").asLong();
        mvc.perform(post(game + "/ready").header("Authorization", alice)).andExpect(status().isConflict());
        postShip(game, alice, "AliceSecret", 0, 2);
        shot(game, alice, 2, 0).andExpect(status().isConflict());
        mvc.perform(post(game + "/join").header("Authorization", bob)).andExpect(status().isOk());
        postShip(game, bob, "BobSecret", 2, 2);
        mvc.perform(post(game + "/ready").header("Authorization", alice)).andExpect(status().isOk());
        mvc.perform(post(game + "/ships").header("Authorization", alice).contentType("application/json")
                .content("{\"shipName\":\"Extra\",\"length\":1,\"startX\":5,\"startY\":0,\"isHorizontal\":true}"))
                .andExpect(status().isConflict());
        shot(game, alice, 2, 0).andExpect(status().isConflict());
        var ready = mvc.perform(post(game + "/ready").header("Authorization", bob))
                .andExpect(status().isOk()).andExpect(jsonPath("$.turnBoardId").value(aliceBoard))
                .andReturn().getResponse();
        long bobBoard = mapper.readTree(ready.getContentAsString()).get("ownBoardId").asLong();
        shot(game, bob, 0, 0).andExpect(status().isConflict());
        shot(game, alice, 8, 0).andExpect(status().isBadRequest());
        mvc.perform(get(game).header("Authorization", alice))
                .andExpect(jsonPath("$.turnBoardId").value(aliceBoard))
                .andExpect(jsonPath("$.ships", hasSize(1)))
                .andExpect(jsonPath("$.ships[0].shipName").value("AliceSecret"));
        shot(game, alice, 2, 0).andExpect(status().isCreated())
                .andExpect(jsonPath("$.turnBoardId").value(bobBoard))
                .andExpect(jsonPath("$.attacks[0].targetBoardId").value(bobBoard));
        shot(game, alice, 3, 0).andExpect(status().isConflict());
        shot(game, bob, 7, 7).andExpect(status().isCreated())
                .andExpect(jsonPath("$.turnBoardId").value(aliceBoard));
        shot(game, alice, 2, 0).andExpect(status().isBadRequest());
        mvc.perform(get(game).header("Authorization", alice))
                .andExpect(jsonPath("$.turnBoardId").value(aliceBoard));
        shot(game, alice, 3, 0).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("WON"))
                .andExpect(jsonPath("$.winnerBoardId").value(aliceBoard))
                .andExpect(jsonPath("$.ships", hasSize(1)))
                .andExpect(jsonPath("$.ships[0].shipName").value("AliceSecret"));
        entityManager.flush();
        entityManager.clear();
        mvc.perform(get(game).header("Authorization", bob)).andExpect(jsonPath("$.ships", hasSize(1)))
                .andExpect(jsonPath("$.ships[0].shipName").value("BobSecret"))
                .andExpect(jsonPath("$.winnerBoardId").value(aliceBoard));
        mvc.perform(get("/api/games").header("Authorization", bob))
                .andExpect(jsonPath("$.content[0].ships", hasSize(1)))
                .andExpect(jsonPath("$.content[0].ships[0].shipName").value("BobSecret"));
        mvc.perform(get(game).header("Authorization", outsider)).andExpect(jsonPath("$.ships", hasSize(0)))
                .andExpect(jsonPath("$.attacks", hasSize(0)));
        mvc.perform(get("/api/games").header("Authorization", alice))
                .andExpect(jsonPath("$.content[0].ships", hasSize(1)))
                .andExpect(jsonPath("$.content[0].ships[0].shipName").value("AliceSecret"));
        mvc.perform(get("/api/games")).andExpect(jsonPath("$.content[0].ships", hasSize(0)))
                .andExpect(jsonPath("$.content[0].attacks", hasSize(0)));
    }
}
