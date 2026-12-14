package es.daw2a.bshipalong.security;

import es.daw2a.bshipalong.domain.AppUser;
import es.daw2a.bshipalong.repository.AppUserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AppUserDetailsServiceTest {
    @Test
    void loadsTheStoredHashAndNoAuthorities() {
        var users = mock(AppUserRepository.class);
        var user = new AppUser("demo");
        user.changePasswordHash(new BCryptPasswordEncoder().encode("example-password"));
        when(users.findByUsername("demo")).thenReturn(Optional.of(user));

        var details = new AppUserDetailsService(users).loadUserByUsername("demo");

        assertThat(details.getUsername()).isEqualTo("demo");
        assertThat(details.getPassword()).isEqualTo(user.getPasswordHash());
        assertThat(details.getAuthorities()).isEmpty();
    }

    @Test
    void unknownAndLegacyAccountsWithoutHashAreNotFound() {
        var users = mock(AppUserRepository.class);
        when(users.findByUsername("missing")).thenReturn(Optional.empty());
        when(users.findByUsername("legacy")).thenReturn(Optional.of(new AppUser("legacy")));
        var service = new AppUserDetailsService(users);

        assertThatThrownBy(() -> service.loadUserByUsername("missing"))
                .isInstanceOf(UsernameNotFoundException.class);
        assertThatThrownBy(() -> service.loadUserByUsername("legacy"))
                .isInstanceOf(UsernameNotFoundException.class);
    }
}
