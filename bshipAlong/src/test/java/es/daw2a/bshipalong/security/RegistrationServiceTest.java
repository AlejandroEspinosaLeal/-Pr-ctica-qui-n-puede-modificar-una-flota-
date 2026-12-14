package es.daw2a.bshipalong.security;

import es.daw2a.bshipalong.domain.AppRole;
import es.daw2a.bshipalong.repository.AppRoleRepository;
import es.daw2a.bshipalong.repository.AppUserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Política de contraseñas del registro: cada condición por separado, el
 * límite de 72 bytes UTF-8 de BCrypt con caracteres multibyte y la ausencia
 * de persistencia cuando la política rechaza la contraseña.
 */
class RegistrationServiceTest {
    private static final String PASSWORD = "Valid-Passw0rd!";

    private final AppUserRepository users = mock(AppUserRepository.class);
    private final PasswordEncoder encoder = mock(PasswordEncoder.class);
    private final AppRoleRepository roles = mock(AppRoleRepository.class);
    private final RegistrationService service = new RegistrationService(users, encoder, roles);

    @Test
    void acceptsPasswordMeetingEveryRule() {
        when(encoder.encode(PASSWORD)).thenReturn("encoded-hash");
        when(roles.findByName("PLAYER")).thenReturn(java.util.Optional.of(new AppRole("PLAYER")));
        when(users.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));

        service.register("policy-ok", PASSWORD);

        verify(encoder).encode(PASSWORD);
        verify(users).saveAndFlush(any());
    }

    @Test
    void rejectsPasswordWithoutUppercase() {
        assertRuleFailsBeforePersistence("lowercase-password-1", "uppercase letter");
    }

    @Test
    void rejectsPasswordWithoutLowercase() {
        assertRuleFailsBeforePersistence("UPPERCASE-PASSWORD-1", "lowercase letter");
    }

    @Test
    void rejectsPasswordWithoutDigit() {
        assertRuleFailsBeforePersistence("Valid-Password!", "digit");
    }

    @Test
    void rejectsPasswordWithoutSymbol() {
        assertRuleFailsBeforePersistence("ValidPassw0rd12", "symbol");
    }

    @Test
    void whitespaceDoesNotCountAsSymbol() {
        assertRuleFailsBeforePersistence("Valid Passw0rd ", "symbol");
    }

    @Test
    void acceptsPasswordAtSeventyTwoBytesWithMultibyteCharacters() {
        String password = "Aa1!" + "é".repeat(34);
        assertEquals(72, password.getBytes(StandardCharsets.UTF_8).length);
        when(encoder.encode(password)).thenReturn("encoded-hash");
        when(roles.findByName("PLAYER")).thenReturn(java.util.Optional.of(new AppRole("PLAYER")));
        when(users.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));

        service.register("byte-limit-72", password);

        verify(encoder).encode(password);
    }

    @Test
    void rejectsPasswordAtSeventyThreeBytesWithMultibyteCharacters() {
        String password = "Aa1!" + "é".repeat(34) + "a";
        assertEquals(73, password.getBytes(StandardCharsets.UTF_8).length);
        when(encoder.encode(any(String.class))).thenReturn("encoded-hash");

        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> service.register("byte-limit-73", password));
        assertEquals("Password exceeds 72 UTF-8 bytes", failure.getMessage());
        // La política se aplica antes de BCrypt: ni siquiera se calcula el hash.
        verifyNoInteractions(encoder);
        verifyNoInteractions(users);
    }

    private void assertRuleFailsBeforePersistence(String password, String expectedMessagePart) {
        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> service.register("policy-rejected", password));
        assertTrue(failure.getMessage().contains(expectedMessagePart));
        assertFalse(failure.getMessage().contains(password));
        // Rechazo de la política antes de hashear o tocar la base de datos.
        verifyNoInteractions(encoder, users);
    }
}
