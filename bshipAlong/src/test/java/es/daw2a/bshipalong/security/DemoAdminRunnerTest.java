package es.daw2a.bshipalong.security;

import es.daw2a.bshipalong.config.DemoAdminRunner;
import es.daw2a.bshipalong.domain.AppRole;
import es.daw2a.bshipalong.repository.AppRoleRepository;
import es.daw2a.bshipalong.repository.AppUserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:demo-admin;DB_CLOSE_DELAY=-1",
        "app.demo.admin.username=demo-admin-test",
        "app.demo.admin.password=demo-admin-password"
})
@ActiveProfiles("demo")
@AutoConfigureMockMvc
class DemoAdminRunnerTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired AppUserRepository users;
    @Autowired AppRoleRepository roles;
    @Autowired PasswordEncoder encoder;
    @Autowired RegistrationService registration;
    @Autowired DemoAdminRunner runner;

    @Test
    void adminCanLoginAndCancel() throws Exception {
        var admin = users.findWithRolesByUsername("demo-admin-test").orElseThrow();
        assertTrue(encoder.matches("demo-admin-password", admin.getPasswordHash()));
        assertEquals(java.util.Set.of("ADMIN"), admin.getRoles().stream().map(AppRole::getName)
                .collect(java.util.stream.Collectors.toSet()));
        String response = mvc.perform(post("/auth/login").contentType("application/json")
                .content(mapper.writeValueAsString(Map.of("username", "demo-admin-test",
                        "password", "demo-admin-password"))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String token = mapper.readTree(response).get("accessToken").asText();
        String location = mvc.perform(post("/api/games").header("Authorization", "Bearer " + token)
                .contentType("application/json").content("{\"boardSize\":10}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getHeader("Location");
        mvc.perform(delete(location).header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());
        String hash = admin.getPasswordHash();
        runner.run();
        assertEquals(hash, users.findByUsername("demo-admin-test").orElseThrow().getPasswordHash());
    }

    @Test
    void collisionDoesNotElevateOrOverwritePlayer() {
        registration.register("admin-collision", "Player-Password1!");
        var before = users.findWithRolesByUsername("admin-collision").orElseThrow();
        String hash = before.getPasswordHash();
        new DemoAdminRunner(users, roles, encoder, "admin-collision", "other-password").run();
        var after = users.findWithRolesByUsername("admin-collision").orElseThrow();
        assertEquals(hash, after.getPasswordHash());
        assertEquals(java.util.Set.of("PLAYER"), after.getRoles().stream().map(AppRole::getName)
                .collect(java.util.stream.Collectors.toSet()));
    }

    @Test
    void demoWithoutCredentialsDoesNothing() {
        long before = users.count();
        new DemoAdminRunner(users, roles, encoder, null, null).run();
        assertEquals(before, users.count());
    }

    @Test
    void invalidConfigurationIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new DemoAdminRunner(users, roles, encoder, "", "password"));
        assertThrows(IllegalArgumentException.class, () -> new DemoAdminRunner(users, roles, encoder, "name", " "));
        assertThrows(IllegalArgumentException.class, () -> new DemoAdminRunner(users, roles, encoder, "name", null));
        assertThrows(IllegalArgumentException.class, () -> new DemoAdminRunner(users, roles, encoder, null, "password"));
        assertThrows(IllegalArgumentException.class, () -> new DemoAdminRunner(users, roles, encoder, "name", "é".repeat(37)));
    }
}
