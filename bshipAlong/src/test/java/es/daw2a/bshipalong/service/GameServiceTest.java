package es.daw2a.bshipalong.service;

import es.daw2a.bshipalong.domain.Game;
import es.daw2a.bshipalong.domain.GameStatus;
import es.daw2a.bshipalong.domain.exceptions.GameNotFoundException;
import es.daw2a.bshipalong.dto.CreateGameDTO;
import es.daw2a.bshipalong.repository.AttackRepository;
import es.daw2a.bshipalong.repository.BoardRepository;
import es.daw2a.bshipalong.repository.GameRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import es.daw2a.bshipalong.repository.ShipRepository;

import org.springframework.data.domain.Pageable;
import java.util.List;

import es.daw2a.bshipalong.dto.CreateGameDTO;
import org.springframework.data.domain.PageImpl;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class GameServiceTest {
    @Mock
    GameRepository repository;
    @Mock
    ShipRepository shipRepository;
    @Mock
    AttackRepository attackRepository;
    @Mock
    BoardRepository boardRepository;
    @InjectMocks
    GameService service;

    private Game pending(long id) {
        Game game = new Game();
        game.setId(id);
        return game;
    }

    @Test
    void createsPendingDto() {
        when(repository.save(any(Game.class))).thenAnswer(call -> {
            Game game = call.getArgument(0);
            game.setId(17L);
            return game;
        });
        CreateGameDTO createGameDTO = new CreateGameDTO(10);
        var result = service.createGame(createGameDTO);
        assertThat(result.id()).isEqualTo(17L);
        assertThat(result.status()).isEqualTo("PENDING");
    }

    @Test
    void retrievesDto() {
        when(repository.findById(17L)).thenReturn(Optional.of(pending(17L)));
        assertThat(service.getGame(17L).id()).isEqualTo(17L);

    }

    @Test
    void missingGameHasSpecificException() {
        when(repository.findById(999L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getGame(999L))
                .isInstanceOf(GameNotFoundException.class);

    }

    @Test
    void listsAndFiltersDtos() {
        when(repository.findByActiveTrue((Pageable) any()))
                .thenReturn(new PageImpl<>(List.of(pending(1L), pending(2L))));
        when(repository.findByActiveTrueAndStatus(eq(GameStatus.PENDING), any()))
                .thenReturn(new PageImpl<>(List.of(pending(1L), pending(2L))));
        when(repository.findByActiveTrueAndStatus(eq(GameStatus.IN_PROGRESS), any()))
                .thenReturn(new PageImpl<>(List.of()));

        assertThat(service.listGames(null, 0, 20).content()).hasSize(2);
        assertThat(service.listGames(GameStatus.PENDING, 0, 20).content()).hasSize(2);
        assertThat(service.listGames(GameStatus.IN_PROGRESS, 0, 20).content()).hasSize(0);
    }

    @Test
    void createsGameWithRequestedBoardSize() {
        when(repository.save(any(Game.class))).thenAnswer(call -> {
            Game game = call.getArgument(0);
            game.setId(17L);
            return game;
        });

        var result = service.createGame(new CreateGameDTO(8));

        assertThat(result.boardSize()).isEqualTo(8);
    }

}