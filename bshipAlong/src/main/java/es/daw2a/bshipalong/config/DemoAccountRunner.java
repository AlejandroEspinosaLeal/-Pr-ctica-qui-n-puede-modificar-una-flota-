package es.daw2a.bshipalong.config;

import es.daw2a.bshipalong.domain.AppUser;
import es.daw2a.bshipalong.repository.AppUserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
@Profile("demo")
@ConditionalOnProperty(name = "app.demo.username")
public class DemoAccountRunner implements CommandLineRunner {
    private final AppUserRepository users;
    private final PasswordEncoder encoder;
    private final String username;
    private final String password;

    public DemoAccountRunner(AppUserRepository users, PasswordEncoder encoder,
            @Value("${app.demo.username}") String username,
            @Value("${app.demo.password}") String password) {
        this.users = users;
        this.encoder = encoder;
        this.username = username;
        this.password = password;
        if (username.isBlank() || password.isBlank()) {
            throw new IllegalArgumentException("Demo credentials must not be blank");
        }
    }

    @Override
    public void run(String... args) {
        if (users.findByUsername(username).isEmpty()) {
            var account = new AppUser(username);
            account.changePasswordHash(encoder.encode(password));
            users.save(account);
        }
    }
}
