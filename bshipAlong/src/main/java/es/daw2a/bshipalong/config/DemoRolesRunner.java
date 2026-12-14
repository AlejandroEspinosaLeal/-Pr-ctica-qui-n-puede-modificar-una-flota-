package es.daw2a.bshipalong.config;

import es.daw2a.bshipalong.service.RoleCatalogLoader;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("demo")
public class DemoRolesRunner implements CommandLineRunner {
    private final RoleCatalogLoader loader;
    public DemoRolesRunner(RoleCatalogLoader loader) { this.loader = loader; }
    @Override public void run(String... args) throws Exception { loader.load(); }
}