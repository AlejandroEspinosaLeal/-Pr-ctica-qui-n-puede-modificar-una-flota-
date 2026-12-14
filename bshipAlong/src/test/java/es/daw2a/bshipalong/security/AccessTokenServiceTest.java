package es.daw2a.bshipalong.security;

import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.time.Instant;
import java.util.List;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AccessTokenServiceTest {
    @Test
    void revocationIsPerTokenAndOldTokensWithoutIdAreRejected() throws Exception {
        var generator = KeyGenerator.getInstance("HmacSHA256");
        generator.init(256);
        SecretKey key = generator.generateKey();
        var service = new AccessTokenService(key);
        String first = service.issue("demo");
        String second = service.issue("demo");
        assertThat(service.verifyMetadata(first).id()).isNotEqualTo(service.verifyMetadata(second).id());
        service.revoke(service.verifyMetadata(first));
        assertThatThrownBy(() -> service.verify(first)).isInstanceOf(JwtException.class);
        assertThat(service.verify(second)).isEqualTo("demo");
        assertThatThrownBy(() -> service.verify(token(key, "bshipalong",
                "bshipalong-client", Instant.now().plusSeconds(900), false))).isInstanceOf(JwtException.class);
    }

    @Test
    void signedTokenIdentifiesItsSubject() throws Exception {
        var generator = KeyGenerator.getInstance("HmacSHA256");
        generator.init(256);
        var service = new AccessTokenService(generator.generateKey());

        String token = service.issue("demo");

        assertThat(service.verify(token)).isEqualTo("demo");
    }

    @Test
    void rejectsTokensWithWrongSignatureIssuerAudienceOrExpiration() throws Exception {
        var generator = KeyGenerator.getInstance("HmacSHA256");
        generator.init(256);
        SecretKey key = generator.generateKey();
        var service = new AccessTokenService(key);
        var now = Instant.now();
        assertThatThrownBy(() -> service.verify(token(generator.generateKey(), "bshipalong",
                "bshipalong-client", now.plusSeconds(900)))).isInstanceOf(JwtException.class);
        assertThatThrownBy(() -> service.verify(token(key, "another-issuer",
                "bshipalong-client", now.plusSeconds(900)))).isInstanceOf(JwtException.class);
        assertThatThrownBy(() -> service.verify(token(key, "bshipalong",
                "another-audience", now.plusSeconds(900)))).isInstanceOf(JwtException.class);
        assertThatThrownBy(() -> service.verify(token(key, "bshipalong",
                "bshipalong-client", now.minusSeconds(120)))).isInstanceOf(JwtException.class);
        assertThatThrownBy(() -> service.verify(service.issue("demo") + "x"))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void rejectsKeysThatAreTooShort() {
        assertThatThrownBy(() -> new AccessTokenService(
                new SecretKeySpec(new byte[16], "HmacSHA256")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsTokenWithoutAudience() throws Exception {
        var generator = KeyGenerator.getInstance("HmacSHA256");
        generator.init(256);
        SecretKey key = generator.generateKey();
        var encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
        var claims = JwtClaimsSet.builder().issuer("bshipalong").subject("demo")
                .id(java.util.UUID.randomUUID().toString())
                .expiresAt(Instant.now().plusSeconds(900)).build();
        String token = encoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
        assertThatThrownBy(() -> new AccessTokenService(key).verify(token))
                .isInstanceOf(JwtException.class);
    }

    private String token(SecretKey key, String issuer, String audience, Instant expiry) {
        return token(key, issuer, audience, expiry, true);
    }

    private String token(SecretKey key, String issuer, String audience, Instant expiry, boolean withId) {
        var encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
        var builder = JwtClaimsSet.builder().issuer(issuer).subject("demo")
                .audience(List.of(audience)).expiresAt(expiry);
        if (withId) builder.id(java.util.UUID.randomUUID().toString());
        var claims = builder.build();
        return encoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }
}
