package es.daw2a.bshipalong.config;

import es.daw2a.bshipalong.repository.AppRoleRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:demoRoles;DB_CLOSE_DELAY=-1")
@ActiveProfiles("demo")
class DemoRolesRunnerTest {
    @Autowired AppRoleRepository roles;

    @Test
    void demoProfileLoadsCatalogAtStartup() {
        assertThat(roles.findByName("PLAYER")).isPresent();
        assertThat(roles.findByName("ADMIN")).isPresent();
    }
}