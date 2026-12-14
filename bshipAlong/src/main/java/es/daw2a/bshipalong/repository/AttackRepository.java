package es.daw2a.bshipalong.repository;
import es.daw2a.bshipalong.domain.Attack;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface AttackRepository extends JpaRepository<Attack, Long> {
    List<Attack> findByGame_Id(Long gameId);
    boolean existsByGame_IdAndXAndY(Long gameId, int x, int y);
}