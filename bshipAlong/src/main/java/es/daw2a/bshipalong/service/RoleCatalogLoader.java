package es.daw2a.bshipalong.service;

import es.daw2a.bshipalong.domain.AppRole;
import es.daw2a.bshipalong.repository.AppRoleRepository;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;
import java.io.IOException;

@Service
public class RoleCatalogLoader {
    private final AppRoleRepository roles;
    private final ObjectMapper mapper;

    public RoleCatalogLoader(AppRoleRepository roles, ObjectMapper mapper) {
        this.roles = roles;
        this.mapper = mapper;
    }

    @Transactional
    public void load() throws IOException {
        try (var stream = new ClassPathResource("catalog/roles.json").getInputStream()) {
            String[] names = mapper.readValue(stream, String[].class);
            for (String name : names) {
                if (roles.findByName(name).isEmpty()) {
                    roles.save(new AppRole(name));
                }
            }
        }
    }
}