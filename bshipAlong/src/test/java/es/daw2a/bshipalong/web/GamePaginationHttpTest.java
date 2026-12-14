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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class GamePaginationHttpTest {
    @Autowired MockMvc mvc;
    @Autowired es.daw2a.bshipalong.security.AccessTokenService tokens;
    @Autowired AppUserRepository users;
    @Autowired AppRoleRepository roles;
    @Autowired PasswordEncoder encoder;

    // Fixture: solo las pruebas que cancelan una partida reciben ADMIN.
    private String token(String... roleNames) throws Exception {
        TestAccounts.ensureAccount(users, roles, encoder, "regression", roleNames);
        return tokens.issue("regression");
    }

    @Test
    void defaultPageFiltersStatusAndKeepsFullGameResponse() throws Exception {
        create(10);
        mvc.perform(get("/api/games").param("status", "PENDING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].boardSize").value(10))
                .andExpect(jsonPath("$.content[0].ships").isArray())
                .andExpect(jsonPath("$.content[0].attacks").isArray())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.first").value(true))
                .andExpect(jsonPath("$.last").value(true));
    }

    @Test
    void pageBoundaryReturnsSecondPage() throws Exception {
        create(8);
        create(9);
        create(10);

        mvc.perform(get("/api/games").param("page", "1").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.first").value(false))
                .andExpect(jsonPath("$.last").value(true));
    }

    @Test
    void pagesAreOrderedByIdAscending() throws Exception {
        long firstId = idFrom(create(8));
        long secondId = idFrom(create(9));
        create(10);

        mvc.perform(get("/api/games").param("page", "0").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(firstId))
                .andExpect(jsonPath("$.content[1].id").value(secondId));
    }

    @Test
    void inactiveGamesAreExcludedWhileStatusFilterIsApplied() throws Exception {
        String location = create(8);
        create(9);
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .delete(location).header("Authorization", "Bearer " + token("ADMIN")))
                .andExpect(status().isNoContent());

        mvc.perform(get("/api/games").param("status", "PENDING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].boardSize").value(9));
    }

    @Test
    void emptyPageHasStableShape() throws Exception {
        create(8);
        create(9);
        mvc.perform(get("/api/games").param("page", "3").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(0)))
                .andExpect(jsonPath("$.page").value(3))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(1))
                .andExpect(jsonPath("$.first").value(false))
                .andExpect(jsonPath("$.last").value(true));
    }

    @Test
    void invalidStatusIsBadRequestErrorPayload() throws Exception {
        mvc.perform(get("/api/games").param("status", "NOT_A_STATUS"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"))
                .andExpect(jsonPath("$.timestamp").isString());
    }

    @Test
    void invalidPageAndSizeAreBadRequest() throws Exception {
        mvc.perform(get("/api/games").param("page", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));
        mvc.perform(get("/api/games").param("size", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));
        mvc.perform(get("/api/games").param("size", "101"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));
    }

    @Test
    void invalidNumbersAreBadRequestErrorPayload() throws Exception {
        mvc.perform(get("/api/games").param("page", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"))
                .andExpect(jsonPath("$.timestamp").isString());
        mvc.perform(get("/api/games").param("size", "xyz"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"))
                .andExpect(jsonPath("$.timestamp").isString());
    }

    private String create(int boardSize) throws Exception {
        return mvc.perform(post("/api/games")
                        .header("Authorization", "Bearer " + token())
                        .contentType("application/json")
                        .content("{\"boardSize\":" + boardSize + "}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getHeader("Location");
    }

    private long idFrom(String location) {
        return Long.parseLong(location.substring(location.lastIndexOf('/') + 1));
    }
}
