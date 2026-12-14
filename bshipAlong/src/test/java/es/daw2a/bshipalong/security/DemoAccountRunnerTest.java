package es.daw2a.bshipalong.security;

import es.daw2a.bshipalong.domain.AppUser;
import es.daw2a.bshipalong.repository.AppUserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:demoAccount;DB_CLOSE_DELAY=-1",
        "app.demo.username=fictional-demo-user",
        "app.demo.password=fictional-demo-password"
})
@ActiveProfiles("demo")
class DemoAccountRunnerTest {
    @Autowired AppUserRepository users;
    @Autowired PasswordEncoder encoder;

    @Test
    void demoAccountHasAHashAndNoPlaintextPassword() {
        AppUser user = users.findByUsername("fictional-demo-user").orElseThrow();
        assertThat(user.getPasswordHash()).isNotEqualTo("fictional-demo-password");
        assertThat(encoder.matches("fictional-demo-password", user.getPasswordHash())).isTrue();
    }
}
