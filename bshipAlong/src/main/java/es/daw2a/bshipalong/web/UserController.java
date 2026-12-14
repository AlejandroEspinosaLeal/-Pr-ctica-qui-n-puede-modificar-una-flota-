package es.daw2a.bshipalong.web;

import es.daw2a.bshipalong.domain.AppRole;
import es.daw2a.bshipalong.domain.exceptions.UserNotFoundException;
import es.daw2a.bshipalong.repository.AppUserRepository;
import es.daw2a.bshipalong.security.RegistrationService;
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users")
public class UserController {
    public record UserResponse(Long id, String username, List<String> roles, boolean active) {}

    private final AppUserRepository users;
    private final RegistrationService registrationService;

    public UserController(AppUserRepository users, RegistrationService registrationService) {
        this.users = users;
        this.registrationService = registrationService;
    }

    @GetMapping
    public List<UserResponse> list() {
        return users.findAllWithRoles().stream()
                .map(user -> new UserResponse(user.getId(), user.getUsername(),
                        user.getRoles().stream().map(AppRole::getName).sorted().toList(),
                        user.isActive()))
                .toList();
    }

    @PostMapping
    public ResponseEntity<AuthController.RegistrationResponse> create(
            @Valid @RequestBody AuthController.RegistrationRequest request) {
        registrationService.register(request.username(), request.password());
        return ResponseEntity.status(201).body(new AuthController.RegistrationResponse(request.username()));
    }

    /** Baja lógica: la cuenta deja de autenticar y conserva su nombre y sus datos. */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deactivate(@PathVariable("id") Long id, Principal principal) {
        var account = users.findById(id)
                .orElseThrow(() -> new UserNotFoundException(id));
        if (account.getUsername().equals(principal.getName())) {
            throw new IllegalStateException("Cannot deactivate your own account");
        }
        if (account.isActive()) {
            account.deactivate();
            users.save(account);
        }
        return ResponseEntity.noContent().build();
    }
}
