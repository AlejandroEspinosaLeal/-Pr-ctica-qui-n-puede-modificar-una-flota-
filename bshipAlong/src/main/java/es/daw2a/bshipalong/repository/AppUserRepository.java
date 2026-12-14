package es.daw2a.bshipalong.repository;

import es.daw2a.bshipalong.domain.AppUser;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Optional;
import java.util.List;

public interface AppUserRepository extends JpaRepository<AppUser, Long> {
    Optional<AppUser> findByUsername(String username);

    // Los roles son LAZY y el filtro de seguridad consulta fuera de una
    // transacción: el join fetch carga el catálogo en la misma consulta.
    @Query("""
            select u from AppUser u
            left join fetch u.roles
            where u.username = :username
            """)
    Optional<AppUser> findWithRolesByUsername(@Param("username") String username);

    @Query("select distinct u from AppUser u left join fetch u.roles order by u.username, u.id")
    List<AppUser> findAllWithRoles();
}
