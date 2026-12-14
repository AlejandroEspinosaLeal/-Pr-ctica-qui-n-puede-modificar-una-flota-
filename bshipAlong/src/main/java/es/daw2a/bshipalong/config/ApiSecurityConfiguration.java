package es.daw2a.bshipalong.config;

import es.daw2a.bshipalong.repository.AppUserRepository;
import es.daw2a.bshipalong.security.AccessTokenService;
import jakarta.servlet.DispatcherType;
import es.daw2a.bshipalong.security.AppUserDetailsService;
import es.daw2a.bshipalong.security.JwtAuthFilter;
import es.daw2a.bshipalong.security.LoginService;
import java.util.Base64;
import java.util.List;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration(proxyBeanMethods = false)
//@EnableMethodSecurity
public class ApiSecurityConfiguration {
    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    UserDetailsService userDetailsService(AppUserRepository users) {
        return new AppUserDetailsService(users);
    }

    @Bean
    AuthenticationManager authenticationManager(UserDetailsService userDetails, PasswordEncoder encoder) {
        var provider = new DaoAuthenticationProvider(userDetails);
        provider.setPasswordEncoder(encoder);
        return new ProviderManager(provider);
    }

    @Bean
    AccessTokenService accessTokenService(@Value("${app.security.jwt.secret}") String secret) {
        byte[] decoded = Base64.getDecoder().decode(secret);
        return new AccessTokenService(new SecretKeySpec(decoded, "HmacSHA256"));
    }

    @Bean
    LoginService loginService(AuthenticationManager authenticationManager, AccessTokenService tokens) {
        return new LoginService(authenticationManager, tokens);
    }

    // CORS sencillo para el desarrollo: un único origen exacto, configurable
    // por entorno con app.cors.allowed-origin, los métodos que la API usa
    // realmente y las cabeceras Authorization/Content-Type. Sin comodines y
    // sin credenciales (el JWT viaja en la cabecera Authorization, no en cookies).
    @Bean
    CorsConfigurationSource corsConfigurationSource(@Value("${app.cors.allowed-origin}") String allowedOrigin) {
        var configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(List.of(allowedOrigin));
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE"));
        configuration.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        var source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", configuration);
        source.registerCorsConfiguration("/auth/**", configuration);
        return source;
    }

    @Bean
    SecurityFilterChain apiFilterChain(HttpSecurity http, AccessTokenService tokens, AppUserRepository users,
            @Qualifier("corsConfigurationSource") CorsConfigurationSource corsSource) throws Exception {
        var bearerErrors = new BearerTokenAuthenticationEntryPoint();
        var jwtFilter = new JwtAuthFilter(tokens, users, bearerErrors);

        return http
                // El filtro CORS de Spring Security se integra en la cadena y
                // atiende las peticiones preflight antes de la autorización.
                .cors(cors -> cors.configurationSource(corsSource))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .csrf(csrf -> csrf.disable())
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.POST, "/auth/login", "/auth/register").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/games", "/api/games/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/users").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/users").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.DELETE, "/api/users/{id}").hasRole("ADMIN")
                        // La cancelación lógica de una partida es una operación ADMIN.
                        .requestMatchers(HttpMethod.DELETE, "/api/games/{id}").hasRole("ADMIN")
                        // El despacho ERROR de Tomcat (sendError -> /error) no
                        // repite la autenticación: si se exigiera, el punto de
                        // entrada bearer sustituiría el estado real (403 -> 401).
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .anyRequest().authenticated())
                // Spring Security calls this entry point when a protected route has no authentication.
                .exceptionHandling(errors -> errors.authenticationEntryPoint(bearerErrors))
                .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class)
                .build();
    }
}
