package es.daw2a.bshipalong.security;

import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class LoginServiceTest {
    @Test
    void successfulLoginReturnsAnAccessToken() {
        var manager = mock(AuthenticationManager.class);
        var tokens = mock(AccessTokenService.class);
        when(manager.authenticate(any())).thenReturn(
                UsernamePasswordAuthenticationToken.authenticated("demo", null, List.of()));
        when(tokens.issue("demo")).thenReturn("signed-token");
        var service = new LoginService(manager, tokens);
        assertThat(service.login("demo", "example-password")).contains("signed-token");
    }

    @Test
    void invalidCredentialsNeverIssueAToken() {
        var manager = mock(AuthenticationManager.class);
        var tokens = mock(AccessTokenService.class);
        when(manager.authenticate(any())).thenThrow(new BadCredentialsException("rejected"));
        var service = new LoginService(manager, tokens);
        assertThat(service.login("demo", "wrong-password")).isEmpty();
        verifyNoInteractions(tokens);
    }
}
