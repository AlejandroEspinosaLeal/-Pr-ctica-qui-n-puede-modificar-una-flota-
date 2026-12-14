package es.daw2a.bshipalong.web;

import es.daw2a.bshipalong.repository.AppRoleRepository;
import es.daw2a.bshipalong.repository.AppUserRepository;
import es.daw2a.bshipalong.repository.GameRepository;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpHeaders;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.ObjectMapper;

// Prueba defensiva contra el servidor real (Tomcat en puerto aleatorio, H2).
// Al responder con sendError (401/403), Tomcat lanza un despacho ERROR hacia
// /error; si la cadena de seguridad vuelve a exigir autenticación en ese
// despacho, el estado original se sustituye (403 -> 401). Aquí se comprueba
// que el estado real de la respuesta llega intacto al cliente.

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ApiErrorDispatchHttpTest {
    @Autowired Environment env;
    @Autowired AppUserRepository users;
    @Autowired AppRoleRepository roles;
    @Autowired PasswordEncoder encoder;
    @Autowired GameRepository games;
    @Autowired ObjectMapper mapper;
    @Autowired JdbcTemplate jdbc;

    private final HttpClient client = HttpClient.newHttpClient();
    private long gameId;

    private static final String[] FIXTURE_USERS = {
            "errdispatch-player", "errdispatch-forbidden", "errdispatch-admin"};
    private static final String[] FIXTURE_ROLES = {"PLAYER", "ADMIN"};

    private String baseUrl() {
        return "http://localhost:" + env.getProperty("local.server.port");
    }

    // Fixture: cuenta persistida con rol y hash (login real, token real).
    private String tokenFor(String username, String roleName) throws Exception {
        TestAccounts.ensureAccount(users, roles, encoder, username, roleName);
        var response = client.send(post("/auth/login",
                        "{\"username\":\"" + username + "\",\"password\":\"fictional-password\"}"),
                HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            throw new IllegalStateException("Login fallido para " + username + ": " + response.statusCode());
        }
        return mapper.readTree(response.body()).get("accessToken").asText();
    }

    private long createCancelableGame(String token) throws Exception {
        var response = client.send(postWithToken("/api/games", "{\"boardSize\": 10}", token),
                HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 201) {
            throw new IllegalStateException("Creación de partida fallida: " + response.statusCode());
        }
        String location = response.headers().firstValue("Location").orElseThrow();
        gameId = Long.parseLong(location.substring("/api/games/".length()));
        return gameId;
    }

    private HttpResponse<String> deleteGame(long id, String token) throws Exception {
        var request = HttpRequest.newBuilder(URI.create(baseUrl() + "/api/games/" + id))
                .DELETE();
        if (token != null) {
            request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> getGame(long id) throws Exception {
        return client.send(HttpRequest.newBuilder(URI.create(baseUrl() + "/api/games/" + id)).GET().build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private HttpRequest post(String path, String body) {
        return HttpRequest.newBuilder(URI.create(baseUrl() + path))
                .header(HttpHeaders.CONTENT_TYPE, "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
    }

    private HttpRequest postWithToken(String path, String body, String token) {
        return HttpRequest.newBuilder(URI.create(baseUrl() + path))
                .header(HttpHeaders.CONTENT_TYPE, "application/json")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
    }

    // Limpieza: la base H2 persiste entre clases en la misma JVM y esta clase
    // no es transaccional (el servidor real necesita datos comprometidos), así
    // que deja atrás partida inactiva, cuentas y roles del catálogo para no
    // contaminar otras pruebas (p. ej. la unicidad de APP_ROLE.NAME).
    @AfterEach
    void leaveNoCommittedFixturesBehind() {
        if (gameId != 0) {
            games.findById(gameId).ifPresent(game -> {
                if (game.isActive()) {
                    game.cancel();
                    games.save(game);
                }
            });
            gameId = 0;
        }
        for (String username : FIXTURE_USERS) {
            users.findWithRolesByUsername(username).ifPresent(user -> {
                for (var role : user.getRoles()) {
                    user.removeRole(role);
                }
                users.saveAndFlush(user);
                jdbc.update("UPDATE board SET player_id = NULL WHERE player_id = ?", user.getId());
                users.delete(user);
            });
        }
        for (String roleName : FIXTURE_ROLES) {
            roles.findByName(roleName).ifPresent(roles::delete);
        }
    }

    // Sin token: 401 con WWW-Authenticate, no transformado por el despacho ERROR.
    @Test
    void cancelWithoutTokenKeepsUnauthorizedOnRealServer() throws Exception {
        String fixture = tokenFor("errdispatch-player", "PLAYER");
        long id = createCancelableGame(fixture);

        var response = deleteGame(id, null);

        org.assertj.core.api.Assertions.assertThat(response.statusCode()).isEqualTo(401);
        org.assertj.core.api.Assertions.assertThat(
                        response.headers().firstValue(HttpHeaders.WWW_AUTHENTICATE).orElse(""))
                .startsWith("Bearer");
    }

    // Con token PLAYER: 403 real; el despacho ERROR de /error no debe
    // sustituir el estado por el 401 del punto de entrada bearer.
    @Test
    void forbiddenCancelKeepsForbiddenOnRealServer() throws Exception {
        String token = tokenFor("errdispatch-forbidden", "PLAYER");
        long id = createCancelableGame(token);

        var response = deleteGame(id, token);

        org.assertj.core.api.Assertions.assertThat(response.statusCode())
                .as("El 403 de autorización no debe transformarse en 401 por el despacho ERROR")
                .isEqualTo(403);
    }

    // Con token ADMIN: 204 y efecto observable (borrado lógico, 404 después).
    @Test
    void adminCancelSucceedsWithNoContentOnRealServer() throws Exception {
        String token = tokenFor("errdispatch-admin", "ADMIN");
        long id = createCancelableGame(token);

        var response = deleteGame(id, token);

        org.assertj.core.api.Assertions.assertThat(response.statusCode()).isEqualTo(204);
        var after = getGame(id);
        org.assertj.core.api.Assertions.assertThat(after.statusCode()).isEqualTo(404);
    }
}
