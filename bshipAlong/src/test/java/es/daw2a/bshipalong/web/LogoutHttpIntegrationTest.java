package es.daw2a.bshipalong.web;

import es.daw2a.bshipalong.domain.AppUser;
import es.daw2a.bshipalong.repository.AppUserRepository;
import es.daw2a.bshipalong.security.AccessTokenService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class LogoutHttpIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired AccessTokenService tokens;
    @Autowired AppUserRepository users;
    @Autowired PasswordEncoder encoder;

    @Test
    void logoutRevokesOnlyThePresentedToken() throws Exception {
        var user = new AppUser("logout-user");
        user.changePasswordHash(encoder.encode("fictional-password"));
        users.saveAndFlush(user);
        String first = tokens.issue("logout-user");
        String second = tokens.issue("logout-user");

        mvc.perform(post("/auth/logout")).andExpect(status().isUnauthorized());
        mvc.perform(post("/auth/logout").header(HttpHeaders.AUTHORIZATION, "Bearer " + first))
                .andExpect(status().isNoContent()).andExpect(content().string(""));
        mvc.perform(get("/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + first))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/auth/logout").header(HttpHeaders.AUTHORIZATION, "Bearer " + first))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + second))
                .andExpect(status().isOk());
    }
}
