package es.daw2a.bshipalong.repository;
import es.daw2a.bshipalong.domain.Ship;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ShipRepository extends JpaRepository<Ship, Long> {
    List<Ship> findByGame_Id(Long gameId);
}