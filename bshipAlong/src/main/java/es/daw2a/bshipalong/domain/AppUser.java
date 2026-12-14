package es.daw2a.bshipalong.domain;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "app_user")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AppUser {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, length = 80)
    private String username;

    @Column(name = "password_hash")
    private String passwordHash;

    @Column(nullable = false)
    private boolean active = true;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "user_role",
            joinColumns = @JoinColumn(name = "user_id"),
            inverseJoinColumns = @JoinColumn(name = "role_id"))
    private Set<AppRole> roles = new HashSet<>();

    public AppUser(String username) { this.username = username; }

    public void changePasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public void addRole(AppRole role) { roles.add(role); }
    public void removeRole(AppRole role) { roles.remove(role); }

    /**
     * La cuenta deja de autenticar, pero conserva su nombre y sus datos.
     * El nombre sigue reservado por la restricción única.
     */
    public void deactivate() { this.active = false; }
}
