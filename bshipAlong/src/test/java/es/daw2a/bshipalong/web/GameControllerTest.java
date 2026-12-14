package es.daw2a.bshipalong.web;

import es.daw2a.bshipalong.domain.GameStatus;
import es.daw2a.bshipalong.domain.exceptions.GameNotFoundException;
import es.daw2a.bshipalong.dto.*;
import es.daw2a.bshipalong.service.GameService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.verifyNoInteractions;

import java.util.List;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(GameController.class)
class GameControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean GameService service;

    private GameResponseDTO pending(long id) {
        return new GameResponseDTO(id, 10, "PENDING", null, List.of(), List.of());
    }

    @Test
    void getsExistingGame() throws Exception {
        when(service.getGame(17L)).thenReturn(pending(17L));
        mvc.perform(get("/api/games/17")).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(17))
                .andExpect(jsonPath("$.status").value("PENDING"));
    }


    @Test
    void missingGameHasErrorPayload() throws Exception {
        when(service.getGame(999L)).thenThrow(new GameNotFoundException(999L));
        mvc.perform(get("/api/games/999"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith("application/json"))
                .andExpect(jsonPath("$.error").value("NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("Game not found: 999"))
                .andExpect(jsonPath("$.timestamp").isNotEmpty());
    }

    @Test void invalidPlacementHasBadRequestPayload() throws Exception {
        var ship = new PlaceShipDTO("A", 2, 7, 0, true);
        when(service.placeShip(1L, ship))
                .thenThrow(new IllegalArgumentException("Ship does not fit horizontally"));
        mvc.perform(post("/api/games/1/ships").contentType("application/json").content("""
                {"shipName":"A","length":2,"startX":7,"startY":0,"isHorizontal":true}
                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"))
                .andExpect(jsonPath("$.message").value("Ship does not fit horizontally"));
    }

    @Test void invalidStateHasConflictPayload() throws Exception {
        when(service.attack(1L, new AttackDTO(0, 0)))
                .thenThrow(new IllegalStateException("Game is not in progress"));
        mvc.perform(post("/api/games/1/attacks").contentType("application/json")
                        .content("{\"x\":0,\"y\":0}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("CONFLICT"))
                .andExpect(jsonPath("$.message").value("Game is not in progress"));
    }

    @Test void validationHasErrorPayload() throws Exception {
        mvc.perform(post("/api/games").contentType("application/json")
                        .content("{\"boardSize\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(jsonPath("$.timestamp").isNotEmpty());
        verifyNoInteractions(service);
    }

    @Test void malformedInputsHaveBadRequestPayload() throws Exception {
        mvc.perform(post("/api/games").contentType("application/json").content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));
        mvc.perform(get("/api/games/not-a-number"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));
        verifyNoInteractions(service);
    }

    @Test
    void rejectsGameWithoutBody() throws Exception {
        mvc.perform(post("/api/games").contentType("application/json"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void listsGames() throws Exception {
        when(service.listGames(null, 0, 20)).thenReturn(
                new PageResponseDTO<>(java.util.List.of(pending(1L)),
                        0, 20, 1, 1, true, true));
        mvc.perform(get("/api/games"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)));
    }

    @Test
    void filtersByStatus() throws Exception {
        when(service.listGames(GameStatus.IN_PROGRESS, 0, 20)).thenReturn(
                new PageResponseDTO<>(java.util.List.of(),
                        0, 20, 0, 0, true, true));
        mvc.perform(get("/api/games").param("status", "IN_PROGRESS"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(0)));
    }

    @Test
    void createAcceptsBoardSizeAndReturnsCreatedLocation() throws Exception {
        when(service.createGame(new CreateGameDTO(8))).thenReturn(
                new GameResponseDTO(17L, 8, "PENDING", null, List.of(), List.of()));

        mvc.perform(post("/api/games").contentType("application/json")
                        .content("{\"boardSize\":8}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/games/17"))
                .andExpect(jsonPath("$.boardSize").value(8));
    }

    @Test void unexpectedFailureHidesInternalDetails() throws Exception {
        when(service.getGame(77L)).thenThrow(new RuntimeException("Internal database detail"));
        mvc.perform(get("/api/games/77"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.error").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.message").value("Unexpected error"))
                .andExpect(jsonPath("$.timestamp").isNotEmpty());
    }

    @Test void protocolErrorsKeepTheirStatus() throws Exception {
        mvc.perform(put("/api/games"))
                .andExpect(status().isMethodNotAllowed());
        mvc.perform(post("/api/games").contentType("text/plain").content("not JSON"))
                .andExpect(status().isUnsupportedMediaType());
        when(service.getGame(17L)).thenReturn(pending(17L));
        mvc.perform(get("/api/games/17").accept("image/png"))
                .andExpect(status().isNotAcceptable());
    }
}