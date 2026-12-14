package es.daw2a.bshipalong.web;

import es.daw2a.bshipalong.domain.AppRole;
import es.daw2a.bshipalong.domain.AppUser;
import es.daw2a.bshipalong.repository.AppRoleRepository;
import es.daw2a.bshipalong.repository.AppUserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Fixtures de cuentas persistidas para pruebas HTTP: un token firmado solo
 * vale si la cuenta existe y tiene hash, así que cada prueba crea la suya.
 * Los roles se conceden caso por caso; solo las pruebas que cancelan una
 * partida necesitan ADMIN.
 */
public final class TestAccounts {
    private TestAccounts() {}

    public static void ensureAccount(AppUserRepository users, AppRoleRepository roles,
            PasswordEncoder encoder, String username, String... roleNames) {
        var user = users.findWithRolesByUsername(username)
                .orElseGet(() -> users.saveAndFlush(new AppUser(username)));
        if (user.getPasswordHash() == null) {
            user.changePasswordHash(encoder.encode("fictional-password"));
        }
        for (String roleName : roleNames) {
            var role = roles.findByName(roleName)
                    .orElseGet(() -> roles.saveAndFlush(new AppRole(roleName)));
            user.addRole(role);
        }
        users.saveAndFlush(user);
    }
}
