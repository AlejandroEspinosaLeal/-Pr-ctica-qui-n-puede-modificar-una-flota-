package es.daw2a.bshipalong.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import es.daw2a.bshipalong.config.DemoAdminRunner;
import es.daw2a.bshipalong.repository.AppRoleRepository;
import es.daw2a.bshipalong.repository.AppUserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * El bean de administración inicial solo existe con los perfiles {@code demo}
 * o {@code dev}: sin perfil y en producción queda desactivado. Test puro
 * offline, sin base de datos.
 */
class DevAdminRunnerProfilesTest {
    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withBean(AppUserRepository.class, () -> mock(AppUserRepository.class))
            .withBean(AppRoleRepository.class, () -> mock(AppRoleRepository.class))
            .withBean(PasswordEncoder.class, () -> mock(PasswordEncoder.class))
            .withUserConfiguration(DemoAdminRunner.class);

    @Test
    void beanIsAbsentWithoutProfiles() {
        contextRunner.run(context -> assertThat(context.getBeansOfType(DemoAdminRunner.class)).isEmpty());
    }

    @Test
    void beanIsAbsentInProduction() {
        contextRunner.withInitializer(this::activateProd)
                .run(context -> assertThat(context.getBeansOfType(DemoAdminRunner.class)).isEmpty());
    }

    @Test
    void beanIsPresentWithDemoProfile() {
        contextRunner.withInitializer(this::activateDemo)
                .run(context -> assertThat(context.getBeansOfType(DemoAdminRunner.class)).hasSize(1));
    }

    @Test
    void beanIsPresentWithDevProfile() {
        contextRunner.withInitializer(this::activateDev)
                .run(context -> assertThat(context.getBeansOfType(DemoAdminRunner.class)).hasSize(1));
    }

    private void activateProd(ConfigurableApplicationContext context) {
        context.getEnvironment().setActiveProfiles("prod");
    }

    private void activateDemo(ConfigurableApplicationContext context) {
        context.getEnvironment().setActiveProfiles("demo");
    }

    private void activateDev(ConfigurableApplicationContext context) {
        context.getEnvironment().setActiveProfiles("dev");
    }
}
