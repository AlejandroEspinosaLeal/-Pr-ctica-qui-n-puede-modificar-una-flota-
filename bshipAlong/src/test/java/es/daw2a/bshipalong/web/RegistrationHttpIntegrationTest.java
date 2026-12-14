package es.daw2a.bshipalong.web;

import es.daw2a.bshipalong.repository.AppUserRepository;
import es.daw2a.bshipalong.repository.AppRoleRepository;
import es.daw2a.bshipalong.domain.AppRole;
import es.daw2a.bshipalong.security.RegistrationService;
import java.sql.SQLException;
import org.springframework.dao.DataIntegrityViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:registration-http;DB_CLOSE_DELAY=-1",
        "spring.profiles.active="
})
@AutoConfigureMockMvc
class RegistrationHttpIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired AppUserRepository users;
    @Autowired PasswordEncoder encoder;
    @Autowired ObjectMapper mapper;
    @Autowired TransactionTemplate transactions;

    private String json(String username, String password) throws Exception {
        return mapper.writeValueAsString(Map.of("username", username, "password", password));
    }

    @Test
    void anonymousRegistrationCreatesHashAndAllowsLogin() throws Exception {
        String username = " RegisterCase ";
        String password = "Valid-Passw0rd!";
        mvc.perform(post("/auth/register").contentType("application/json").content(json(username, password)))
                .andExpect(status().isCreated())
                .andExpect(content().json(mapper.writeValueAsString(Map.of("username", username)), true));
        var stored = users.findByUsername(username).orElseThrow();
        assertNotEquals(password, stored.getPasswordHash());
        assertTrue(encoder.matches(password, stored.getPasswordHash()));
        var response = mvc.perform(post("/auth/login").contentType("application/json").content(json(username, password)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String token = mapper.readTree(response).get("accessToken").asText();
        mvc.perform(get("/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.username").value(username));
        transactions.executeWithoutResult(status ->
                assertEquals(java.util.Set.of("PLAYER"), users.findByUsername(username).orElseThrow()
                        .getRoles().stream().map(AppRole::getName).collect(java.util.stream.Collectors.toSet())));
        String location = mvc.perform(post("/api/games")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json").content("{\"boardSize\":10}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getHeader("Location");
        mvc.perform(delete(location).header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
        mvc.perform(get(location)).andExpect(status().isOk());
    }

    @Test
    void duplicateDoesNotOverwriteExistingPassword() throws Exception {
        String name = "duplicate-registration";
        mvc.perform(post("/auth/register").contentType("application/json").content(json(name, "First-Password1!")))
                .andExpect(status().isCreated());
        String hash = users.findByUsername(name).orElseThrow().getPasswordHash();
        mvc.perform(post("/auth/register").contentType("application/json").content(json(name, "Second-Password2!")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.password").doesNotExist());
        assertEquals(hash, users.findByUsername(name).orElseThrow().getPasswordHash());
    }

    @Test
    void concurrentDuplicateHasOneWinner() throws Exception {
        String body = json("concurrent-registration", "Valid-Password1!");
        try (var executor = Executors.newFixedThreadPool(2)) {
            var start = new java.util.concurrent.CountDownLatch(1);
            var first = executor.submit(() -> {
                start.await();
                return mvc.perform(post("/auth/register").contentType("application/json").content(body))
                        .andReturn().getResponse().getStatus();
            });
            var second = executor.submit(() -> {
                start.await();
                return mvc.perform(post("/auth/register").contentType("application/json").content(body))
                        .andReturn().getResponse().getStatus();
            });
            start.countDown();
            assertEquals(java.util.Set.of(201, 409), java.util.Set.of(first.get(), second.get()));
        }
    }

    @Test
    void invalidInputReturnsBadRequestWithoutExposingCredentials() throws Exception {
        String[] bodies = {
                "{}", "{\"username\":\" \",\"password\":\"valid-password\"}",
                json("a".repeat(81), "valid-password"), json("short-password", "short"),
                json("long-password", "é".repeat(37)),
                "{\"username\":\"missing-password\"}", "{\"username\":\"bad-json\","
        };
        for (String body : bodies) {
            String response = mvc.perform(post("/auth/register").contentType("application/json").content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.password").doesNotExist())
                    .andExpect(jsonPath("$.passwordHash").doesNotExist())
                    .andExpect(jsonPath("$.accessToken").doesNotExist())
                    .andReturn().getResponse().getContentAsString();
            assertFalse(response.contains("valid-password"));
            assertFalse(response.contains("é".repeat(37)));
        }
    }

    @Test
    void passwordPolicyViolationReturnsBadRequestWithoutAccountOrEcho() throws Exception {
        String password = "lowercase-password-1";
        String response = mvc.perform(post("/auth/register").contentType("application/json")
                        .content(json("policy-case", password)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.password").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        assertTrue(response.contains("uppercase letter"));
        assertFalse(response.contains(password));
        assertTrue(users.findByUsername("policy-case").isEmpty());
    }

    @Test
    void acceptsPasswordAtBcryptByteLimit() throws Exception {
        String password = "Aa1!" + "é".repeat(34);
        assertEquals(72, password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length);
        mvc.perform(post("/auth/register").contentType("application/json")
                        .content(json("byte-limit", password)))
                .andExpect(status().isCreated());
    }

    @Test
    void rejectsPasswordBeyondBcryptByteLimitWithoutCreatingAccount() throws Exception {
        String password = "Aa1!" + "é".repeat(34) + "a";
        assertEquals(73, password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length);
        mvc.perform(post("/auth/register").contentType("application/json")
                        .content(json("byte-limit-73", password)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.password").doesNotExist());
        assertTrue(users.findByUsername("byte-limit-73").isEmpty());
    }

    @Test
    void unrelatedIntegrityViolationsAreNotReportedAsDuplicateUsernames() {
        var repository = mock(AppUserRepository.class);
        var failure = new DataIntegrityViolationException("database failure",
                new SQLException("duplicate key violates unique constraint \"other_constraint\"", "23505"));
        when(repository.saveAndFlush(any())).thenThrow(failure);
        var roles = mock(AppRoleRepository.class);
        when(roles.findByName("PLAYER")).thenReturn(java.util.Optional.of(new AppRole("PLAYER")));
        var service = new RegistrationService(repository, encoder, roles);
        assertSame(failure, assertThrows(DataIntegrityViolationException.class,
                () -> service.register("unrelated-constraint", "Valid-Password1!")));
    }
}
