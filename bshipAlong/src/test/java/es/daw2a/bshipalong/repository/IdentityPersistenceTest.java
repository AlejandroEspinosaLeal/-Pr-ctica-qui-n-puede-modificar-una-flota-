package es.daw2a.bshipalong.repository;

import es.daw2a.bshipalong.domain.AppRole;
import es.daw2a.bshipalong.domain.AppUser;
import es.daw2a.bshipalong.domain.UserProfile;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Transactional
class IdentityPersistenceTest {
    @Autowired AppUserRepository users;
    @Autowired UserProfileRepository profiles;
    @Autowired AppRoleRepository roles;
    @Autowired EntityManager em;

    @Test
    void userCanExistWithoutProfile() {
        var user = users.saveAndFlush(new AppUser("ana"));
        assertThat(profiles.findByUser_Id(user.getId())).isEmpty();
    }

    @Test
    void profileReferencesOneUser() {
        var user = users.saveAndFlush(new AppUser("bea"));
        profiles.saveAndFlush(new UserProfile(user, "Bea"));
        em.clear();
        var profile = profiles.findByUser_Id(user.getId()).orElseThrow();
        assertThat(profile.getDisplayName()).isEqualTo("Bea");
        assertThat(profile.getUser().getUsername()).isEqualTo("bea");
    }

    @Test
    void databaseRejectsTwoProfilesForTheSameUser() {
        var user = users.saveAndFlush(new AppUser("carla"));
        profiles.saveAndFlush(new UserProfile(user, "Carla"));
        assertThatThrownBy(() -> profiles.saveAndFlush(new UserProfile(user, "Otra")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void databaseRejectsDuplicateUsernames() {
        users.saveAndFlush(new AppUser("daniel"));
        assertThatThrownBy(() -> users.saveAndFlush(new AppUser("daniel")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void usersShareRoleAndRemovingAssignmentKeepsRole() {
        AppRole player = roles.findByName("PLAYER")
                .orElseGet(() -> roles.saveAndFlush(new AppRole("PLAYER")));
        AppUser first = users.saveAndFlush(new AppUser("eva"));
        AppUser second = users.saveAndFlush(new AppUser("fran"));
        first.addRole(player);
        first.addRole(player);
        second.addRole(player);
        users.saveAndFlush(first);
        users.saveAndFlush(second);
        Long firstId = first.getId(), secondId = second.getId(), roleId = player.getId();
        em.clear();

        AppUser loaded = users.findById(firstId).orElseThrow();
        assertThat(loaded.getRoles()).extracting(AppRole::getName).containsExactly("PLAYER");
        loaded.removeRole(loaded.getRoles().iterator().next());
        users.saveAndFlush(loaded);
        em.clear();

        assertThat(users.findById(firstId).orElseThrow().getRoles()).isEmpty();
        assertThat(users.findById(secondId).orElseThrow().getRoles())
                .extracting(AppRole::getName).containsExactly("PLAYER");
        assertThat(roles.findById(roleId)).isPresent();
    }
}
