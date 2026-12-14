package es.daw2a.bshipalong.security;

import es.daw2a.bshipalong.domain.AppUser;
import es.daw2a.bshipalong.repository.AppUserRepository;
import es.daw2a.bshipalong.repository.AppRoleRepository;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.Locale;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RegistrationService {
    private final AppUserRepository users;
    private final PasswordEncoder encoder;
    private final AppRoleRepository roles;

    public RegistrationService(AppUserRepository users, PasswordEncoder encoder, AppRoleRepository roles) {
        this.users = users;
        this.encoder = encoder;
        this.roles = roles;
    }

    @Transactional
    public void register(String username, String password) {
        validatePasswordPolicy(password);
        var user = new AppUser(username);
        user.changePasswordHash(encoder.encode(password));
        user.addRole(roles.findByName("PLAYER")
                .orElseThrow(() -> new IllegalStateException("PLAYER role is missing")));
        try {
            // The database constraint also resolves simultaneous registrations.
            users.saveAndFlush(user);
        } catch (DataIntegrityViolationException ex) {
            for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
                if (cause instanceof SQLException sql && isUsernameViolation(sql)) {
                    throw new IllegalStateException("Username already exists");
                }
            }
            throw ex;
        }
    }

    /**
     * Política de contraseñas del registro, aplicada antes de calcular el
     * hash BCrypt. El mínimo de longitud lo garantiza la validación del DTO;
     * aquí se comprueba el límite de 72 bytes UTF-8 de BCrypt y, de forma
     * explícita y por separado, que aparezca al menos una mayúscula, una
     * minúscula, un dígito y un símbolo o signo de puntuación. El espacio en
     * blanco no cuenta como símbolo. El mensaje nunca incluye la contraseña.
     */
    private void validatePasswordPolicy(String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException("Password exceeds 72 UTF-8 bytes");
        }
        boolean hasUppercase = false;
        boolean hasLowercase = false;
        boolean hasDigit = false;
        boolean hasSymbol = false;
        for (int i = 0; i < password.length(); ) {
            int codePoint = password.codePointAt(i);
            i += Character.charCount(codePoint);
            if (Character.isUpperCase(codePoint)) {
                hasUppercase = true;
            } else if (Character.isLowerCase(codePoint)) {
                hasLowercase = true;
            } else if (Character.isDigit(codePoint)) {
                hasDigit = true;
            } else if (!Character.isWhitespace(codePoint) && !Character.isLetterOrDigit(codePoint)) {
                hasSymbol = true;
            }
        }
        if (!hasUppercase) {
            throw new IllegalArgumentException("Password must contain an uppercase letter");
        }
        if (!hasLowercase) {
            throw new IllegalArgumentException("Password must contain a lowercase letter");
        }
        if (!hasDigit) {
            throw new IllegalArgumentException("Password must contain a digit");
        }
        if (!hasSymbol) {
            throw new IllegalArgumentException("Password must contain a symbol or punctuation sign");
        }
    }

    private boolean isUsernameViolation(SQLException sql) {
        if (!"23505".equals(sql.getSQLState()) || sql.getMessage() == null) {
            return false;
        }
        String message = sql.getMessage().toLowerCase(Locale.ROOT);
        int start = message.indexOf('"');
        int end = start < 0 ? -1 : message.indexOf('"', start + 1);
        if (end < 0) {
            return false;
        }
        String constraint = message.substring(start + 1, end);
        // H2 includes an index suffix; PostgreSQL reports the constraint name.
        return constraint.matches("(?:[a-z0-9_-]+\\.)?uk_app_user_username(?:\\s+index\\s.*)?");
    }
}
