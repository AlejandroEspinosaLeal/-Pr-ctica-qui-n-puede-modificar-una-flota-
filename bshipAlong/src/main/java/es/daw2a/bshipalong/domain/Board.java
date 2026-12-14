package es.daw2a.bshipalong.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "board")
@Getter
public class Board {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Las partidas heredadas conservan su tablero único; las nuevas pueden
    // tener un tablero por jugador. V10 no asigna dueño a los tableros heredados.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "game_id", nullable = false)
    private Game game;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "player_id")
    @Setter
    private AppUser player;

    @Column(nullable = false)
    @Setter
    private boolean ready;

    protected Board() {}
    public Board(Game game) {
        this.game = game;
    }
}
