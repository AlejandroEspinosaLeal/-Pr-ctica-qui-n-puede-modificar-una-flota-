package es.daw2a.bshipalong.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import es.daw2a.bshipalong.config.DemoAdminRunner;
import es.daw2a.bshipalong.domain.AppRole;
import es.daw2a.bshipalong.repository.AppRoleRepository;
import es.daw2a.bshipalong.repository.AppUserRepository;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

/**
 * Activación de desarrollo del runner de administración: perfil {@code dev}
 * con propiedades dedicadas {@code app.dev.admin.*}, independiente de demo.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:dev-admin;DB_CLOSE_DELAY=-1",
        "app.dev.admin.username=dev-admin-test",
        "app.dev.admin.password=dev-admin-password"
})
@ActiveProfiles("dev")
@AutoConfigureMockMvc
class DevAdminRunnerTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired AppUserRepository users;
    @Autowired AppRoleRepository roles;
    @Autowired PasswordEncoder encoder;
    @Autowired DemoAdminRunner runner;

    @Test
    void devAdminIsCreatedAndCanLogin() throws Exception {
        var admin = users.findWithRolesByUsername("dev-admin-test").orElseThrow();
        assertTrue(encoder.matches("dev-admin-password", admin.getPasswordHash()));
        assertEquals(java.util.Set.of("ADMIN"), admin.getRoles().stream().map(AppRole::getName)
                .collect(java.util.stream.Collectors.toSet()));
        String response = mvc.perform(post("/auth/login").contentType("application/json")
                .content(mapper.writeValueAsString(Map.of("username", "dev-admin-test",
                        "password", "dev-admin-password"))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(mapper.readTree(response).has("accessToken"));
    }

    @Test
    void devRunnerIsIdempotent() {
        String hash = users.findWithRolesByUsername("dev-admin-test").orElseThrow().getPasswordHash();
        runner.run();
        assertEquals(hash, users.findWithRolesByUsername("dev-admin-test").orElseThrow().getPasswordHash());
    }

    @Test
    void devProfileWithoutCredentialsDoesNothing() {
        MockEnvironment empty = new MockEnvironment();
        empty.setActiveProfiles("dev");
        long before = users.count();
        new DemoAdminRunner(users, roles, encoder, empty, null, null, null, null).run();
        assertEquals(before, users.count());
    }

    @Test
    void partialDevCredentialsAreRejected() {
        MockEnvironment env = new MockEnvironment();
        assertThrows(IllegalArgumentException.class,
                () -> new DemoAdminRunner(users, roles, encoder, env, null, null, "only-user", null));
        assertThrows(IllegalArgumentException.class,
                () -> new DemoAdminRunner(users, roles, encoder, env, null, null, null, "only-password"));
        assertThrows(IllegalArgumentException.class,
                () -> new DemoAdminRunner(users, roles, encoder, env, null, null, " ", "password"));
    }
}

/**
 * Las credenciales de desarrollo solo aplican con el perfil {@code dev} activo:
 * fuera de él se ignoran y no crean cuentas.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:dev-admin-outside;DB_CLOSE_DELAY=-1",
        "app.dev.admin.username=dev-admin-ignored",
        "app.dev.admin.password=dev-admin-password"
})
@ActiveProfiles("demo")
class DevAdminCredentialsOutsideDevProfileTest {
    @Autowired AppUserRepository users;
    @Autowired DemoAdminRunner runner;

    @Test
    void devCredentialsAreIgnoredWithoutDevProfile() {
        assertFalse(users.findByUsername("dev-admin-ignored").isPresent());
        runner.run();
        assertFalse(users.findByUsername("dev-admin-ignored").isPresent());
    }
}

/**
 * Con los perfiles {@code demo} y {@code dev} activos a la vez y ambas parejas
 * configuradas, las credenciales de desarrollo tienen precedencia.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:dev-admin-precedence;DB_CLOSE_DELAY=-1",
        "app.demo.admin.username=demo-admin-loser",
        "app.demo.admin.password=demo-admin-password",
        "app.dev.admin.username=dev-admin-winner",
        "app.dev.admin.password=dev-admin-password"
})
@ActiveProfiles({"demo", "dev"})
class DevAdminPrecedenceTest {
    @Autowired AppUserRepository users;

    @Test
    void devCredentialsWinOverDemoWhenBothProfilesActive() {
        assertTrue(users.findByUsername("dev-admin-winner").isPresent());
        assertFalse(users.findByUsername("demo-admin-loser").isPresent());
    }
}
