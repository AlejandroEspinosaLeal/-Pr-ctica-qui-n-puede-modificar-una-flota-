package es.daw2a.bshipalong.security;

import es.daw2a.bshipalong.repository.AppUserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.web.filter.OncePerRequestFilter;

public class JwtAuthFilter extends OncePerRequestFilter {
    public static final String VERIFIED_TOKEN_ATTRIBUTE = "es.daw2a.bshipalong.security.verifiedToken";
    private final AccessTokenService tokens;
    private final AppUserRepository users;
    private final DefaultBearerTokenResolver resolver = new DefaultBearerTokenResolver();
    private final BearerTokenAuthenticationEntryPoint entryPoint;

    public JwtAuthFilter(AccessTokenService tokens, AppUserRepository users, BearerTokenAuthenticationEntryPoint entryPoint) {
        this.tokens = tokens;
        this.users = users;
        this.entryPoint = entryPoint;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String token;
        try {
            // The filter asks Spring to parse the Authorization header using bearer-token rules.
            token = resolver.resolve(request);
        } catch (OAuth2AuthenticationException invalid) {
            entryPoint.commence(request, response, invalid);
            return;
        }

        if (token != null) {
            AccessTokenService.VerifiedToken verified;
            try {
                verified = tokens.verifyMetadata(token);
            } catch (JwtException invalid) {
                SecurityContextHolder.clearContext();
                // The filter calls the entry point even for public routes when a token is invalid.
                entryPoint.commence(request, response, new InvalidBearerTokenException("Invalid or expired access token", invalid));
                return;
            }
            // El token solo demuestra la identidad; los roles se leen del
            // catálogo persistido en cada petición, nunca del propio token.
            // Una cuenta desactivada o sin hash (pre-V6) deja de poder usar el
            // token aunque siga firmado y no caducado: el filtro la rechaza
            // con 401 en lugar de autenticarla sin autoridades.
            String username = verified.username();
            var account = users.findWithRolesByUsername(username)
                    .filter(user -> user.isActive() && user.getPasswordHash() != null);
            if (account.isEmpty()) {
                SecurityContextHolder.clearContext();
                entryPoint.commence(request, response,
                        new InvalidBearerTokenException("Unknown or unusable account"));
                return;
            }
            var authorities = account.get().getRoles().stream()
                    .map(role -> new SimpleGrantedAuthority("ROLE_" + role.getName()))
                    .toList();
            var authentication = UsernamePasswordAuthenticationToken.authenticated(username, null, authorities);
            var context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(authentication);
            SecurityContextHolder.setContext(context);
            // Controllers receive verified claims, never an untrusted header or raw token.
            request.setAttribute(VERIFIED_TOKEN_ATTRIBUTE, verified);
        }
        chain.doFilter(request, response);
    }
}
