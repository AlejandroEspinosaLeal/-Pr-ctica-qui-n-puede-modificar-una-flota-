package es.daw2a.bshipalong.security;

import java.util.Optional;

import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;

public class LoginService {
    private final AuthenticationManager authenticationManager;
    private final AccessTokenService tokens;

    public LoginService(AuthenticationManager authenticationManager, AccessTokenService tokens) {
        this.authenticationManager = authenticationManager;
        this.tokens = tokens;
    }

    public Optional<String> login(String username, String password) {
        try {
            var authentication = authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated(username, password));
            return Optional.of(tokens.issue(authentication.getName()));
        } catch (AuthenticationException rejected) {
            return Optional.empty();
        }
    }
}
