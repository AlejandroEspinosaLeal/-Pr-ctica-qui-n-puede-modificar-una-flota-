package es.daw2a.bshipalong.security;

import es.daw2a.bshipalong.domain.AppUser;
import es.daw2a.bshipalong.repository.AppUserRepository;
import es.daw2a.bshipalong.repository.BoardRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Defensa del filtro: un token firmado y no caducado deja de bastar cuando la
 * cuenta ya no existe o es inutilizable (sin hash, pre-V6). La ruta de
 * comprobación es POST /api/games, que solo exige autenticación, sin roles,
 * así que el rechazo solo puede venir del filtro de identidades.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class JwtAuthFilterAccountGuardTest {
    @Autowired MockMvc mvc;
    @Autowired AccessTokenService tokens;
    @Autowired AppUserRepository users;
    @Autowired BoardRepository boards;
    @Autowired PasswordEncoder encoder;
    @Autowired ObjectMapper mapper;

    private String login(String username, String password) throws Exception {
        var response = mvc.perform(post("/auth/login").contentType("application/json")
                        .content("{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, password)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return mapper.readTree(response).get("accessToken").asText();
    }

    // Login real y eliminación posterior: el token no ha caducado, pero la
    // identidad ya no existe y el filtro debe rechazarlo con 401.
    @Test
    void rejectsTheTokenOnceTheAccountIsDeleted() throws Exception {
        var user = new AppUser("guard-deleted");
        user.changePasswordHash(encoder.encode("fictional-password"));
        users.saveAndFlush(user);

        String token = login("guard-deleted", "fictional-password");

        mvc.perform(post("/api/games")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"boardSize\":8}"))
                .andExpect(status().isCreated());

        var deletedUser = users.findByUsername("guard-deleted").orElseThrow();
        boards.findAll().stream()
                .filter(board -> board.getPlayer() != null
                        && deletedUser.getId().equals(board.getPlayer().getId()))
                .forEach(board -> {
                    board.setPlayer(null);
                    boards.save(board);
                });
        boards.flush();
        users.delete(deletedUser);
        users.flush();

        mvc.perform(post("/api/games")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"boardSize\":8}"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, startsWith("Bearer")));
    }

    // Cuenta pre-V6 sin hash: no puede hacer login, así que el token se firma
    // localmente con el mismo servicio que usa la aplicación.
    @Test
    void rejectsATokenForAnAccountWithoutPasswordHash() throws Exception {
        users.saveAndFlush(new AppUser("guard-legacy"));

        mvc.perform(post("/api/games")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokens.issue("guard-legacy"))
                        .contentType("application/json")
                        .content("{\"boardSize\":8}"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, startsWith("Bearer")));
    }

    // Cuenta que nunca existió: token firmado localmente, identidad no
    // resoluble en el catálogo persistido.
    @Test
    void rejectsATokenForAnAccountThatNeverExisted() throws Exception {
        mvc.perform(post("/api/games")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokens.issue("guard-unknown"))
                        .contentType("application/json")
                        .content("{\"boardSize\":8}"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, startsWith("Bearer")));
    }
}
