package es.daw2a.bshipalong.web;

import es.daw2a.bshipalong.domain.exceptions.ShipNotFoundException;
import es.daw2a.bshipalong.dto.GameResponseDTO;
import es.daw2a.bshipalong.dto.PlaceShipDTO;
import es.daw2a.bshipalong.service.GameService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(GameController.class)
class ShipUpdateWebTest {
    @Autowired MockMvc mvc;
    @MockitoBean GameService service;

    private GameResponseDTO game() {
        return new GameResponseDTO(1L, 8, "IN_PROGRESS", null,
                List.of(new GameResponseDTO.ShipDTO(2L, "B", 3, 2, 2, false, false)),
                List.of());
    }

    @Test void putShipReturnsOk() throws Exception {
        var request = new PlaceShipDTO("B", 3, 2, 2, false);
        when(service.replaceShip(1L, 2L, request)).thenReturn(game());

        mvc.perform(put("/api/games/1/ships/2")
                        .contentType("application/json")
                        .content("""
                                {"shipName":"B","length":3,"startX":2,"startY":2,"isHorizontal":false}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ships[0].shipName").value("B"))
                .andExpect(jsonPath("$.ships[0].length").value(3));
    }

    @Test void patchShipReturnsOk() throws Exception {
        when(service.patchShip(eq(1L), eq(2L), any(JsonNode.class))).thenReturn(game());

        mvc.perform(patch("/api/games/1/ships/2")
                        .contentType("application/json")
                        .content("{\"shipName\":\"B\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ships[0].shipName").value("B"));
    }

    @Test void missingShipReturns404() throws Exception {
        when(service.replaceShip(eq(1L), eq(999L), any(PlaceShipDTO.class)))
                .thenThrow(new ShipNotFoundException(999L));

        mvc.perform(put("/api/games/1/ships/999")
                        .contentType("application/json")
                        .content("""
                                {"shipName":"B","length":3,"startX":2,"startY":2,"isHorizontal":false}
                                """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
    }

    @Test void editAfterAttackReturns409() throws Exception {
        when(service.patchShip(eq(1L), eq(2L), any(JsonNode.class)))
                .thenThrow(new IllegalStateException("Cannot edit ships after the first attack"));

        mvc.perform(patch("/api/games/1/ships/2")
                        .contentType("application/json")
                        .content("{\"startY\":1}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("CONFLICT"));
    }

    @Test void putWithoutRequiredFieldsReturns400() throws Exception {
        mvc.perform(put("/api/games/1/ships/2")
                        .contentType("application/json")
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"));
        verifyNoInteractions(service);
    }
}