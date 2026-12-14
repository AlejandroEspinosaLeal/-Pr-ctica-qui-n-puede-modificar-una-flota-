package es.daw2a.bshipalong.web;

import es.daw2a.bshipalong.domain.exceptions.GameNotFoundException;
import es.daw2a.bshipalong.dto.*;
import es.daw2a.bshipalong.service.GameService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import java.util.List;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(GameController.class)
class GameOperationsWebTest {
    @Autowired MockMvc mvc;
    @MockitoBean GameService service;

    private GameResponseDTO game(String status) {
        return new GameResponseDTO(1L, 8, status, null, List.of(), List.of());
    }

    @Test void placeShipUsesService() throws Exception {
        var request = new PlaceShipDTO("A", 2, 0, 0, true);
        when(service.placeShip(1L, request)).thenReturn(game("IN_PROGRESS"));
        mvc.perform(post("/api/games/1/ships").contentType("application/json").content("""
                {"shipName":"A","length":2,"startX":0,"startY":0,"isHorizontal":true}
                """))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/games/1"))
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"));
        verify(service).placeShip(1L, request);
    }

    @Test void attackUsesService() throws Exception {
        var request = new AttackDTO(0, 0);
        when(service.attack(1L, request)).thenReturn(game("IN_PROGRESS"));
        mvc.perform(post("/api/games/1/attacks").contentType("application/json")
                        .content("{\"x\":0,\"y\":0}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/games/1"));
        verify(service).attack(1L, request);
    }

    @Test void cancelUsesService() throws Exception {
        mvc.perform(delete("/api/games/1"))
                .andExpect(status().isNoContent()).andExpect(content().string(""));
        verify(service).cancelGame(1L);
    }

    @Test void missingCancelReturns404() throws Exception {
        doThrow(new GameNotFoundException(999L)).when(service).cancelGame(999L);
        mvc.perform(delete("/api/games/999")).andExpect(status().isNotFound());
    }

    @Test void invalidStateReturns409() throws Exception
    {
        when(service.attack(1L, new AttackDTO(0, 0)))
                .thenThrow(new IllegalStateException("Game not in progress"));
        mvc.perform(post("/api/games/1/attacks").contentType("application/json")
                        .content("{\"x\":0,\"y\":0}"))
                .andExpect(status().isConflict());
    }
}