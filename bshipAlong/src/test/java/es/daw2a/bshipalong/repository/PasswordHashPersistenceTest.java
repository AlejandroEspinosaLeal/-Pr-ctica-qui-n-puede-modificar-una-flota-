package es.daw2a.bshipalong.repository;

import es.daw2a.bshipalong.domain.AppUser;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Transactional
class PasswordHashPersistenceTest {
    @Autowired AppUserRepository users;

    @Test
    void existingUsersMayRemainWithoutCredential() {
        AppUser user = users.saveAndFlush(new AppUser("legacy-test"));
        assertThat(users.findById(user.getId()).orElseThrow().getPasswordHash()).isNull();
    }

    @Test
    void aHashCanBeStoredAndCheckedWithoutStoringThePassword() {
        var encoder = new BCryptPasswordEncoder();
        var user = new AppUser("login-test");
        String password = "fictional-test-only";
        user.changePasswordHash(encoder.encode(password));
        users.saveAndFlush(user);
        var hash = users.findById(user.getId()).orElseThrow().getPasswordHash();
        assertThat(hash).isNotEqualTo(password);
        assertThat(encoder.matches(password, hash)).isTrue();
        assertThat(encoder.matches("wrong", hash)).isFalse();
    }
}
