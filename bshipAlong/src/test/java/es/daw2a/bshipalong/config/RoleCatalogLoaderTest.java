package es.daw2a.bshipalong.config;

import es.daw2a.bshipalong.repository.AppRoleRepository;
import es.daw2a.bshipalong.service.RoleCatalogLoader;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.context.ApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Transactional
class RoleCatalogLoaderTest {
    @Autowired RoleCatalogLoader loader;
    @Autowired AppRoleRepository roles;
    @Autowired ApplicationContext context;

    @Test
    void demoRunnerIsDisabledByDefault() {
        assertThat(context.getBeansOfType(DemoRolesRunner.class)).isEmpty();
    }

    @Test
    void loadingTwiceDoesNotDuplicateRoles() throws Exception {
        loader.load();
        loader.load();
        assertThat(roles.findByName("PLAYER")).isPresent();
        assertThat(roles.findByName("ADMIN")).isPresent();
        assertThat(roles.count()).isEqualTo(2);
    }
}