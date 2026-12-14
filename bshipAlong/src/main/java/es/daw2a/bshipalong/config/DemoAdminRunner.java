package es.daw2a.bshipalong.config;

import es.daw2a.bshipalong.domain.AppUser;
import es.daw2a.bshipalong.repository.AppRoleRepository;
import es.daw2a.bshipalong.repository.AppUserRepository;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Crea una cuenta de administración inicial al arrancar, solo en entornos
 * controlados. Nunca actúa en producción ni sin perfil explícito.
 *
 * <p>Perfiles y propiedades (documentación de activación):
 * <ul>
 *   <li>Sin perfil o con perfil {@code prod}: el bean no se crea; el runner
 *       queda desactivado. Adicionalmente {@code run()} se ignora si
 *       {@code prod} está activo.</li>
 *   <li>Perfil {@code demo}: comportamiento original; usa
 *       {@code app.demo.admin.username} y {@code app.demo.admin.password}.</li>
 *   <li>Perfil {@code dev}: activación explícita de desarrollo, independiente
 *       de demo; usa las propiedades dedicadas
 *       {@code app.dev.admin.username} y {@code app.dev.admin.password}.
 *       Con el perfil {@code dev} activo y ambas parejas configuradas, las
 *       credenciales de desarrollo tienen precedencia.</li>
 * </ul>
 *
 * <p>Credenciales explícitas y sin valores por defecto: cada pareja es opcional
 * como conjunto, pero si se indica un valor debe indicarse el otro y ser
 * válidos; una configuración parcial lanza {@link IllegalArgumentException}
 * al arrancar. Con un perfil activo sin credenciales el runner no hace nada.
 *
 * <p>No eleva ni sobrescribe cuentas existentes: si el nombre de usuario ya
 * existe, termina sin cambios (conserva su contraseña y sus roles). No registra
 * secretos: no hay logging y los mensajes de error no contienen valores.
 *
 * <p>El rol {@code ADMIN} debe existir (Flyway V7 lo siembra); si falta, lanza
 * {@link IllegalStateException} para fallar rápido.
 */
@Component
@Profile({"demo", "dev"})
public class DemoAdminRunner implements CommandLineRunner {
    private final AppUserRepository users;
    private final AppRoleRepository roles;
    private final PasswordEncoder encoder;
    private final Environment environment;
    private final Credentials demoCredentials;
    private final Credentials devCredentials;

    /** Constructor principal usado por Spring: credenciales de demo y de dev. */
    @Autowired
    public DemoAdminRunner(AppUserRepository users, AppRoleRepository roles, PasswordEncoder encoder,
            Environment environment,
            @Value("${app.demo.admin.username:#{null}}") String demoUsername,
            @Value("${app.demo.admin.password:#{null}}") String demoPassword,
            @Value("${app.dev.admin.username:#{null}}") String devUsername,
            @Value("${app.dev.admin.password:#{null}}") String devPassword) {
        this.users = users;
        this.roles = roles;
        this.encoder = encoder;
        this.environment = environment;
        this.demoCredentials = credentials(demoUsername, demoPassword, "demo");
        this.devCredentials = credentials(devUsername, devPassword, "dev");
    }

    /** Comodidad para uso directo estilo demo (sin credenciales de dev). */
    public DemoAdminRunner(AppUserRepository users, AppRoleRepository roles, PasswordEncoder encoder,
            String username, String password) {
        this(users, roles, encoder, null, username, password, null, null);
    }

    private record Credentials(String username, String password) {}

    private Credentials credentials(String username, String password, String kind) {
        if (username == null && password == null) {
            return null;
        }
        if (username == null || password == null || username.isBlank() || password.isBlank()
                || username.length() > 80 || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException("Invalid " + kind + " admin credentials");
        }
        return new Credentials(username, password);
    }

    @Override
    @Transactional
    public void run(String... args) {
        Credentials target = resolve();
        if (target == null || users.findByUsername(target.username()).isPresent()) {
            return;
        }
        var admin = new AppUser(target.username());
        admin.changePasswordHash(encoder.encode(target.password()));
        admin.addRole(roles.findByName("ADMIN")
                .orElseThrow(() -> new IllegalStateException("ADMIN role is missing")));
        users.saveAndFlush(admin);
    }

    /**
     * Resuelve qué credenciales aplicar: las de desarrollo solo si el perfil
     * {@code dev} está activo; nunca si {@code prod} está activo.
     */
    private Credentials resolve() {
        if (hasProfile("prod")) {
            return null;
        }
        if (devCredentials != null && hasProfile("dev")) {
            return devCredentials;
        }
        return demoCredentials;
    }

    private boolean hasProfile(String profile) {
        return environment != null && Arrays.asList(environment.getActiveProfiles()).contains(profile);
    }
}
