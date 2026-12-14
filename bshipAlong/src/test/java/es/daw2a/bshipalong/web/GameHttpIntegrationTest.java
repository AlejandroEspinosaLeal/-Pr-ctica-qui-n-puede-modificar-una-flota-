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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class GameHttpIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired es.daw2a.bshipalong.security.AccessTokenService tokens;
    @Autowired AppUserRepository users;
    @Autowired AppRoleRepository roles;
    @Autowired PasswordEncoder encoder;

    // Fixture: el token solo vale con una cuenta persistida, válida y con hash.
    private String token(String... roleNames) throws Exception {
        TestAccounts.ensureAccount(users, roles, encoder, "regression", roleNames);
        return tokens.issue("regression");
    }

    @Test
    void createsPersistsAndRetrievesGame() throws Exception {
        String location = mvc.perform(post("/api/games")
                        .header("Authorization", "Bearer " + token())
                        .contentType("application/json")
                        .content("{\"boardSize\": 10}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", startsWith("/api/games/")))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn().getResponse().getHeader("Location");
        mvc.perform(get(location))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"));
        mvc.perform(get("/api/games").param("status", "PENDING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20));
    }
}
