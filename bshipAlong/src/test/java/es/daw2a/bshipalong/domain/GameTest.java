package es.daw2a.bshipalong.domain;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

public class GameTest {

    @Test
    void newGameShouldBePending() {
        var game = new Game();
        assertThat(game.getStatus()).isEqualTo(GameStatus.PENDING);
    }


}
