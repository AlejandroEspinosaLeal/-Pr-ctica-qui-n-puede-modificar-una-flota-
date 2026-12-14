package es.daw2a.bshipalong.web;

import es.daw2a.bshipalong.domain.AppUser;
import es.daw2a.bshipalong.repository.AppRoleRepository;
import es.daw2a.bshipalong.repository.AppUserRepository;
import es.daw2a.bshipalong.security.AccessTokenService;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:user-management-http;DB_CLOSE_DELAY=-1",
        "spring.profiles.active="
})
@AutoConfigureMockMvc
@Transactional
class UserManagementHttpIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired AppUserRepository users;
    @Autowired AppRoleRepository roles;
    @Autowired PasswordEncoder encoder;
    @Autowired AccessTokenService tokens;
    @Autowired ObjectMapper mapper;
    String admin;
    String player;

    @BeforeEach
    void setUp() {
        var administrator = new AppUser("aaa-admin");
        administrator.changePasswordHash(encoder.encode("admin-password"));
        administrator.addRole(roles.findByName("ADMIN").orElseThrow());
        administrator.addRole(roles.findByName("PLAYER").orElseThrow());
        users.saveAndFlush(administrator);
        var ordinary = new AppUser("zzz-player");
        ordinary.changePasswordHash(encoder.encode("player-password"));
        ordinary.addRole(roles.findByName("PLAYER").orElseThrow());
        users.saveAndFlush(ordinary);
        admin = "Bearer " + tokens.issue("aaa-admin");
        player = "Bearer " + tokens.issue("zzz-player");
    }

    @Test
    void endpointsRequireAdminAndListOnlySafeSortedFields() throws Exception {
        String body = "{\"username\":\"new-user\",\"password\":\"valid-password\"}";
        mvc.perform(get("/api/users")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/users").contentType("application/json").content(body))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/users").header("Authorization", player)).andExpect(status().isForbidden());
        mvc.perform(post("/api/users").header("Authorization", player)
                .contentType("application/json").content(body)).andExpect(status().isForbidden());
        String response = mvc.perform(get("/api/users").header("Authorization", admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        var list = mapper.readTree(response);
        assertEquals(2, list.size());
        assertEquals("aaa-admin", list.get(0).get("username").asText());
        assertEquals("zzz-player", list.get(1).get("username").asText());
        assertEquals(4, list.get(0).size());
        assertTrue(list.get(0).get("id").asLong() > 0);
        assertEquals("ADMIN", list.get(0).get("roles").get(0).asText());
        assertEquals("PLAYER", list.get(0).get("roles").get(1).asText());
        assertTrue(list.get(0).get("active").asBoolean());
        assertEquals(4, list.get(1).size());
        assertFalse(response.contains("password"));
    }

    @Test
    void adminCreatesPlayerWhoCanLoginAndDuplicateIsConflict() throws Exception {
        String password = "Valid-Password1!";
        String body = mapper.writeValueAsString(Map.of("username", "new-user", "password", password,
                "roles", new String[]{"ADMIN"}));
        mvc.perform(post("/api/users").header("Authorization", admin)
                        .contentType("application/json").content(body))
                .andExpect(status().isCreated())
                .andExpect(content().json("{\"username\":\"new-user\"}", true));
        var created = users.findWithRolesByUsername("new-user").orElseThrow();
        assertTrue(encoder.matches(password, created.getPasswordHash()));
        assertEquals(java.util.Set.of("PLAYER"),
                created.getRoles().stream().map(role -> role.getName()).collect(java.util.stream.Collectors.toSet()));
        String login = mvc.perform(post("/auth/login").contentType("application/json")
                        .content(mapper.writeValueAsString(Map.of("username", "new-user", "password", password))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String newToken = "Bearer " + mapper.readTree(login).get("accessToken").asText();
        mvc.perform(get("/api/users").header("Authorization", newToken)).andExpect(status().isForbidden());
        mvc.perform(post("/api/users").header("Authorization", admin)
                .contentType("application/json").content(body)).andExpect(status().isConflict());
    }

    @Test
    void creationUsesRegistrationValidation() throws Exception {
        for (String body : new String[]{"{}", "{\"username\":\" \",\"password\":\"valid-password\"}",
                "{\"username\":\"user\",\"password\":\"short\"}",
                mapper.writeValueAsString(Map.of("username", "a".repeat(81), "password", "valid-password")),
                mapper.writeValueAsString(Map.of("username", "user", "password", "é".repeat(37)))}) {
            mvc.perform(post("/api/users").header("Authorization", admin)
                    .contentType("application/json").content(body)).andExpect(status().isBadRequest());
        }
    }

    @Test
    void adminDeactivatesPlayerAndThatAccountStopsAuthenticating() throws Exception {
        long id = users.findByUsername("zzz-player").orElseThrow().getId();

        mvc.perform(delete("/api/users/" + id)).andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/users/" + id).header("Authorization", player))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/users/" + id).header("Authorization", admin))
                .andExpect(status().isNoContent());

        // El token emitido antes de la baja deja de servir y el login falla.
        mvc.perform(get("/auth/me").header("Authorization", player)).andExpect(status().isUnauthorized());
        mvc.perform(post("/auth/login").contentType("application/json")
                        .content("{\"username\":\"zzz-player\",\"password\":\"player-password\"}"))
                .andExpect(status().isUnauthorized());

        String list = mvc.perform(get("/api/users").header("Authorization", admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertFalse(mapper.readTree(list).get(1).get("active").asBoolean());

        // Repetir la baja no falla.
        mvc.perform(delete("/api/users/" + id).header("Authorization", admin))
                .andExpect(status().isNoContent());

        // El nombre sigue reservado: no se puede reutilizar con otra contraseña.
        // Va al final porque la violación de unicidad deja la transacción de prueba
        // marcada para revertir y no admite más peticiones.
        mvc.perform(post("/auth/register").contentType("application/json")
                        .content("{\"username\":\"zzz-player\",\"password\":\"Another-Password1!\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void adminCannotDeactivateOwnAccount() throws Exception {
        long id = users.findByUsername("aaa-admin").orElseThrow().getId();

        mvc.perform(delete("/api/users/" + id).header("Authorization", admin))
                .andExpect(status().isConflict());
        mvc.perform(get("/api/users").header("Authorization", admin)).andExpect(status().isOk());
    }

    @Test
    void deactivatingAnUnknownUserReturnsNotFound() throws Exception {
        mvc.perform(delete("/api/users/999999").header("Authorization", admin))
                .andExpect(status().isNotFound());
    }
}
