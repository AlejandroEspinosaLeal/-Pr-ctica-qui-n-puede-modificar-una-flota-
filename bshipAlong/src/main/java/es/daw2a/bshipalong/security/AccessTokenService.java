package es.daw2a.bshipalong.security;

import javax.crypto.SecretKey;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;

public class AccessTokenService {
    private static final String ISSUER = "bshipalong";
    private static final String AUDIENCE = "bshipalong-client";
    private final JwtEncoder encoder;
    private final NimbusJwtDecoder decoder;
    // Revocations are local to this process and are lost on restart.
    private final ConcurrentHashMap<String, Instant> revoked = new ConcurrentHashMap<>();

    public record VerifiedToken(String username, String id, Instant expiresAt) {}

    public AccessTokenService(SecretKey key) {
        if (key == null || key.getEncoded() == null || key.getEncoded().length < 32) {
            throw new IllegalArgumentException("JWT key must have at least 256 bits");
        }
        this.encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
        this.decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        this.decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(ISSUER));
    }

    public String issue(String username) {
        var now = Instant.now();
        var claims = JwtClaimsSet.builder().issuer(ISSUER).subject(username)
                .id(UUID.randomUUID().toString())
                .audience(java.util.List.of(AUDIENCE))
                .issuedAt(now).expiresAt(now.plusSeconds(900)).build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    public String verify(String token) {
        return verifyMetadata(token).username();
    }

    public VerifiedToken verifyMetadata(String token) {
        Jwt jwt = decode(token);
        return new VerifiedToken(jwt.getSubject(), jwt.getId(), jwt.getExpiresAt());
    }

    public void revoke(VerifiedToken token) {
        cleanup();
        revoked.put(token.id(), token.expiresAt());
    }

    private void cleanup() {
        Instant now = Instant.now();
        revoked.entrySet().removeIf(entry -> !entry.getValue().isAfter(now));
    }

    public Jwt decode(String token) {
        Jwt jwt = decoder.decode(token);
        if (jwt.getExpiresAt() == null || jwt.getSubject() == null
                || jwt.getSubject().isBlank() || jwt.getAudience() == null
                || !jwt.getAudience().contains(AUDIENCE) || jwt.getId() == null
                || jwt.getId().isBlank()) {
            throw new JwtException("Invalid access token claims");
        }
        cleanup();
        if (revoked.containsKey(jwt.getId())) {
            throw new JwtException("Revoked access token");
        }
        // Check expiry after lookup: cleanup may have removed an expired revocation concurrently.
        if (!jwt.getExpiresAt().isAfter(Instant.now())) {
            throw new JwtException("Expired access token");
        }
        return jwt;
    }
}
