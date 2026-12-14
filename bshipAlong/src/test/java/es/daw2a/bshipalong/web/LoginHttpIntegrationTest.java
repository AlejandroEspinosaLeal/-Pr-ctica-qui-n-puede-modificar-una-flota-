package es.daw2a.bshipalong.web;

import es.daw2a.bshipalong.domain.AppRole;
import es.daw2a.bshipalong.domain.AppUser;
import es.daw2a.bshipalong.repository.AppRoleRepository;
import es.daw2a.bshipalong.repository.AppUserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Referencia de dominio: Game.cancel() solo bloquea WON; una partida PENDING
// es cancelable, y la cancelación es un borrado lógico (active = false).

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class LoginHttpIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired AppUserRepository users;
    @Autowired PasswordEncoder encoder;
    @Autowired ObjectMapper mapper;

    @Test
    void loginAndBearerAuthenticationUseTheRealSecurityChain() throws Exception {
        var user = new AppUser("login-http-test");
        user.changePasswordHash(encoder.encode("fictional-password"));
        users.saveAndFlush(user);

        mvc.perform(get("/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, startsWith("Bearer")));
        mvc.perform(post("/auth/login").contentType("application/json")
                        .content("{\"username\":\"login-http-test\",\"password\":\"wrong\"}"))
                .andExpect(status().isUnauthorized());
        var response = mvc.perform(post("/auth/login").contentType("application/json")
                        .content("{\"username\":\"login-http-test\",\"password\":\"fictional-password\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        String token = mapper.readTree(response).get("accessToken").asText();
        mvc.perform(get("/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("login-http-test"));
        mvc.perform(get("/auth/me").header("Authorization", "Bearer " + token + "x"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void publicGameListStillAcceptsAnonymousRequestsButRejectsMalformedBearerHeaders() throws Exception {
        mvc.perform(get("/api/games")).andExpect(status().isOk());

        mvc.perform(get("/api/games").header(HttpHeaders.AUTHORIZATION, "Bearer "))
                .andExpect(status().isUnauthorized())
                .andExpect(header().exists(HttpHeaders.WWW_AUTHENTICATE));
    }

    @Autowired es.daw2a.bshipalong.repository.GameRepository games;
    @Autowired AppRoleRepository roles;

    // Fixture: cuenta con un rol del catálogo, JWT del login real y una partida
    // cancelable creada por la API (POST /api/games con ese token).
    private String tokenFor(String username, String roleName) throws Exception {
        var role = roles.findByName(roleName)
                .orElseGet(() -> roles.saveAndFlush(new AppRole(roleName)));
        var user = new AppUser(username);
        user.changePasswordHash(encoder.encode("fictional-password"));
        user.addRole(role);
        users.saveAndFlush(user);
        var response = mvc.perform(post("/auth/login").contentType("application/json")
                        .content("{\"username\":\"" + username + "\",\"password\":\"fictional-password\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return mapper.readTree(response).get("accessToken").asText();
    }

    private long createCancelableGame(String token) throws Exception {
        String location = mvc.perform(post("/api/games")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"boardSize\": 10}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", startsWith("/api/games/")))
                .andReturn().getResponse().getHeader("Location");
        return Long.parseLong(location.substring("/api/games/".length()));
    }

    // Contrato DELETE /api/games/{id}: la cancelación queda protegida por rol;
    // solo ADMIN puede cancelar. Un PLAYER autenticado recibe 403 y la partida
    // sigue activa y cancelable.
    @Test
    void playerCannotCancelAGame() throws Exception {
        String token = tokenFor("player-cannot-cancel", "PLAYER");
        long id = createCancelableGame(token);

        mvc.perform(delete("/api/games/" + id).header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());

        // La partida sigue activa y cancelable: no se canceló.
        var game = games.findById(id).orElseThrow();
        assertThat(game.isActive()).isTrue();
        assertThat(game.getStatus()).isEqualTo(es.daw2a.bshipalong.domain.GameStatus.PENDING);
        assertThat(game.getCancelledAt()).isNull();
        mvc.perform(get("/api/games/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    // Contrato sin token: la cancelación no es anónima; 401 y partida intacta.
    @Test
    void cancelWithoutTokenIsUnauthorized() throws Exception {
        String token = tokenFor("cancel-no-token-fixture", "PLAYER");
        long id = createCancelableGame(token);

        mvc.perform(delete("/api/games/" + id))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, startsWith("Bearer")));

        var game = games.findById(id).orElseThrow();
        assertThat(game.isActive()).isTrue();
        assertThat(game.getStatus()).isEqualTo(es.daw2a.bshipalong.domain.GameStatus.PENDING);
    }

    // Contrato ADMIN: 204 y efecto observable (borrado lógico de la partida).
    @Test
    void adminCancelsAGame() throws Exception {
        String token = tokenFor("admin-cancels-game", "ADMIN");
        long id = createCancelableGame(token);

        mvc.perform(delete("/api/games/" + id).header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        var game = games.findById(id).orElseThrow();
        assertThat(game.isActive()).isFalse();
        assertThat(game.getStatus()).isEqualTo(es.daw2a.bshipalong.domain.GameStatus.CANCELLED);
        assertThat(game.getCancelledAt()).isNotNull();
        // Tras la cancelación lógica, la partida ya no se sirve por la API.
        mvc.perform(get("/api/games/" + id))
                .andExpect(status().isNotFound());
    }
}
