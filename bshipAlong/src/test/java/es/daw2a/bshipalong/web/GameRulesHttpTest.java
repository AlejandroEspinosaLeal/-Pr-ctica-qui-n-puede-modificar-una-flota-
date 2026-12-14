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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest @AutoConfigureMockMvc @Transactional
class GameRulesHttpTest {
    @Autowired MockMvc mvc;
    @Autowired es.daw2a.bshipalong.security.AccessTokenService tokens;
    @Autowired AppUserRepository users;
    @Autowired AppRoleRepository roles;
    @Autowired PasswordEncoder encoder;

    // Fixture: solo la prueba de cancelación recibe ADMIN.
    private String token(String... roleNames) throws Exception {
        TestAccounts.ensureAccount(users, roles, encoder, "regression", roleNames);
        return tokens.issue("regression");
    }

    private String opponentToken() throws Exception {
        TestAccounts.ensureAccount(users, roles, encoder, "regression-opponent");
        return tokens.issue("regression-opponent");
    }

    private String create() throws Exception {
        return mvc.perform(post("/api/games").header("Authorization", "Bearer " + token()).contentType("application/json")
                        .content("{\"boardSize\":8}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getHeader("Location");
    }
    @Test void playsAndWinsThroughHttp() throws Exception {
        String game = create();
        String opponent = opponentToken();
        mvc.perform(post(game + "/join").header("Authorization", "Bearer " + opponent))
                .andExpect(status().isOk());
        mvc.perform(post(game + "/ships").header("Authorization", "Bearer " + token()).contentType("application/json").content("""
                {"shipName":"A","length":1,"startX":0,"startY":0,"isHorizontal":true}
                """))
                .andExpect(status().isCreated()).andExpect(header().string("Location", game))
                .andExpect(jsonPath("$.status").value("PENDING"));
        mvc.perform(post(game + "/ships").header("Authorization", "Bearer " + opponent).contentType("application/json").content("""
                {"shipName":"B","length":1,"startX":0,"startY":0,"isHorizontal":true}
                """))
                .andExpect(status().isCreated());
        mvc.perform(post(game + "/ready").header("Authorization", "Bearer " + token())).andExpect(status().isOk());
        mvc.perform(post(game + "/ready").header("Authorization", "Bearer " + opponent)).andExpect(status().isOk());
        mvc.perform(post(game + "/attacks").header("Authorization", "Bearer " + token()).contentType("application/json")
                        .content("{\"x\":0,\"y\":0}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("WON"));
        mvc.perform(post(game + "/attacks").header("Authorization", "Bearer " + token()).contentType("application/json")
                        .content("{\"x\":1,\"y\":1}"))
                .andExpect(status().isConflict());
    }
    @Test void cancelsAndReturns404() throws Exception {
        String game = create();
        mvc.perform(delete(game).header("Authorization", "Bearer " + token("ADMIN"))).andExpect(status().isNoContent());
        mvc.perform(get(game)).andExpect(status().isNotFound());
    }
    @Test void rejectsInvalidShipAndConflict() throws Exception {
        String game = create();
        mvc.perform(post(game + "/ships").header("Authorization", "Bearer " + token()).contentType("application/json")
                        .content("{}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post(game + "/attacks").header("Authorization", "Bearer " + token()).contentType("application/json")
                        .content("{\"x\":0,\"y\":0}"))
                .andExpect(status().isConflict());
        mvc.perform(post(game + "/ships").header("Authorization", "Bearer " + token()).contentType("application/json").content("""
                {"shipName":"A","length":2,"startX":7,"startY":0,"isHorizontal":true}
                """))
                .andExpect(status().isBadRequest());
    }
}
