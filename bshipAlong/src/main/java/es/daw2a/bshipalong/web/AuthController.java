package es.daw2a.bshipalong.web;

import es.daw2a.bshipalong.security.LoginService;
import es.daw2a.bshipalong.security.RegistrationService;
import es.daw2a.bshipalong.security.AccessTokenService;
import es.daw2a.bshipalong.security.JwtAuthFilter;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import java.security.Principal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/auth")
public class AuthController {
    public record LoginRequest(@NotBlank String username, @NotBlank String password) {}
    public record LoginResponse(String accessToken, String tokenType) {}
    public record RegistrationRequest(@NotBlank @Size(max = 80) String username,
                                      @NotBlank @Size(min = 12) String password) {}
    public record RegistrationResponse(String username) {}

    private final LoginService loginService;
    private final RegistrationService registrationService;
    private final AccessTokenService tokens;

    public AuthController(LoginService loginService, RegistrationService registrationService, AccessTokenService tokens) {
        this.loginService = loginService;
        this.registrationService = registrationService;
        this.tokens = tokens;
    }

    @PostMapping("/register")
    public ResponseEntity<RegistrationResponse> register(@Valid @RequestBody RegistrationRequest request) {
        registrationService.register(request.username(), request.password());
        return ResponseEntity.status(201).body(new RegistrationResponse(request.username()));
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        return loginService.login(request.username(), request.password())
                .map(token -> ResponseEntity.ok(new LoginResponse(token, "Bearer")))
                .orElseGet(() -> ResponseEntity.status(401).build());
    }

    @GetMapping("/me")
    public java.util.Map<String, String> me(Principal principal) {
        return java.util.Map.of("username", principal.getName());
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            @RequestAttribute(value = JwtAuthFilter.VERIFIED_TOKEN_ATTRIBUTE, required = false)
            AccessTokenService.VerifiedToken token) {
        if (token == null) {
            return ResponseEntity.status(401).build();
        }
        tokens.revoke(token);
        return ResponseEntity.noContent().build();
    }
}
