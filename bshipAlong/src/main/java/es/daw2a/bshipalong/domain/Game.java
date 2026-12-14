package es.daw2a.bshipalong.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "game")
@Getter @Setter
public class Game {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "board_size", nullable = false)
    private int boardSize;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private GameStatus status;
    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;
    @Column(nullable = false)
    private boolean active = true;
    @Column(name = "cancelled_at")
    private LocalDateTime cancelledAt;
    @Column(name = "creator_board_id")
    private Long creatorBoardId;
    @Column(name = "turn_board_id")
    private Long turnBoardId;
    @Column(name = "winner_board_id")
    private Long winnerBoardId;

    // Lado inverso: mappedBy nombra el campo Java Ship.game, no la columna game_id.
    // La lista se inicializa para que una partida nueva pueda recibir barcos.
    @OneToMany(mappedBy = "game")
    private List<Ship> ships = new ArrayList<>();

    public Game() { this(10); }
    public Game(int boardSize) {
        this.boardSize = boardSize;
        this.status = GameStatus.PENDING;
    }

    // Coordina los dos lados en memoria. No hace INSERT ni valida el tablero.
    public void addShip(Ship ship) {
        if (ship == null) {
            throw new IllegalArgumentException("Ship is required");
        }
        if (ship.getGame() != null && ship.getGame() != this) {
            throw new IllegalStateException("Ship already belongs to another game");
        }
        if (!ships.contains(ship)) {
            ships.add(ship);
        }
        ship.setGame(this);
    }

    public void cancel() {
        if(status == GameStatus.WON){
            throw new IllegalStateException("Cannot cancel finished game");
        }
        status = GameStatus.CANCELLED;
        active = false;
        cancelledAt = LocalDateTime.now();
    }

    @PrePersist
    void onCreate() {
        if (createdAt == null) createdAt = LocalDateTime.now();
    }
}
