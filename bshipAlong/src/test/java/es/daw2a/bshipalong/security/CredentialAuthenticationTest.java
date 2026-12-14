package es.daw2a.bshipalong.security;

import es.daw2a.bshipalong.domain.AppUser;
import es.daw2a.bshipalong.repository.AppUserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Cadena real: AuthenticationManager → DaoAuthenticationProvider → AppUserDetailsService → BCrypt. */
class CredentialAuthenticationTest {
    private final AppUserRepository users = mock(AppUserRepository.class);
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
    private final ProviderManager manager;

    CredentialAuthenticationTest() {
        var user = new AppUser("demo");
        user.changePasswordHash(encoder.encode("example-password"));
        when(users.findByUsername("demo")).thenReturn(Optional.of(user));
        when(users.findByUsername("legacy")).thenReturn(Optional.of(new AppUser("legacy")));
        when(users.findByUsername("missing")).thenReturn(Optional.empty());
        var provider = new DaoAuthenticationProvider(new AppUserDetailsService(users));
        provider.setPasswordEncoder(encoder);
        manager = new ProviderManager(provider);
    }

    @Test
    void acceptsTheCorrectPasswordForAnExistingAccount() {
        var result = manager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated("demo", "example-password"));

        assertThat(result.isAuthenticated()).isTrue();
        assertThat(result.getName()).isEqualTo("demo");
    }

    @Test
    void rejectsWrongPasswordUnknownUserAndLegacyAccountAlike() {
        assertThatThrownBy(() -> manager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated("demo", "wrong-password")))
                .isInstanceOf(BadCredentialsException.class);
        assertThatThrownBy(() -> manager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated("missing", "example-password")))
                .isInstanceOf(BadCredentialsException.class);
        assertThatThrownBy(() -> manager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated("legacy", "example-password")))
                .isInstanceOf(BadCredentialsException.class);
    }
}
