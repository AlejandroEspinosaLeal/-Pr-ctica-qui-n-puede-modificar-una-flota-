package es.daw2a.bshipalong.web;


import es.daw2a.bshipalong.domain.GameStatus;
import es.daw2a.bshipalong.dto.*;
import es.daw2a.bshipalong.service.GameService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import jakarta.validation.Valid;

import java.net.URI;
import java.security.Principal;
import java.util.List;
import tools.jackson.databind.JsonNode;


@RestController
@RequestMapping("/api/games")
public class GameController {
    private final GameService service;

    public GameController(GameService service) {
        this.service = service;
    }

    @GetMapping("/{id}")
    public ResponseEntity<GameResponseDTO> get(@PathVariable("id") Long id) {
            return ResponseEntity.ok(service.getGame(id));
    }

    @PostMapping
    public ResponseEntity<GameResponseDTO> create(@Valid @RequestBody CreateGameDTO dto) {
        return created(service.createGame(dto));
    }

    @GetMapping
    public PageResponseDTO<GameResponseDTO> list(
            @RequestParam(name = "status", required = false) GameStatus status,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "20") int size) {
        if (page < 0) {
            throw new IllegalArgumentException("page must be greater than or equal to 0");
        }
        if (size < 1 || size > 100) {
            throw new IllegalArgumentException("size must be between 1 and 100");
        }
        return service.listGames(status, page, size);
    }

    @PostMapping("/{id}/join")
    public ResponseEntity<GameResponseDTO> join(@PathVariable("id") Long id, Principal principal) {
        return ResponseEntity.ok(service.joinGame(id, principal == null ? null : principal.getName()));
    }

    @PostMapping("/{id}/ready")
    public ResponseEntity<GameResponseDTO> ready(@PathVariable("id") Long id) {
        return ResponseEntity.ok(service.ready(id));
    }

    @PostMapping("/{id}/ships")
    public ResponseEntity<GameResponseDTO> place(@PathVariable("id") Long id,
                                                 @Valid @RequestBody PlaceShipDTO dto,
                                                 Principal principal) {
        GameResponseDTO game = principal == null
                ? service.placeShip(id, dto)
                : service.placeShip(id, dto, principal.getName());
        return created(game);
    }

    @PostMapping("/{id}/attacks")
    public ResponseEntity<GameResponseDTO> attack(@PathVariable("id") Long id,
                                                  @Valid @RequestBody AttackDTO dto,
                                                  Principal principal) {
        GameResponseDTO game = principal == null
                ? service.attack(id, dto)
                : service.attack(id, dto, principal.getName());
        return created(game);
    }

    @DeleteMapping("/{id}")
    // Method-level alternative: enable @EnableMethodSecurity and move the role check here.
    // @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> cancel(@PathVariable("id") Long id) {
        service.cancelGame(id);
        return ResponseEntity.noContent().build();
    }


    @PutMapping("/{id}/ships/{shipId}")
    public ResponseEntity<GameResponseDTO> replaceShip(@PathVariable("id") Long id,
                                                       @PathVariable("shipId") Long shipId,
                                                       @Valid @RequestBody PlaceShipDTO dto) {
        return ResponseEntity.ok(service.replaceShip(id, shipId, dto));
    }

    @PatchMapping("/{id}/ships/{shipId}")
    public ResponseEntity<GameResponseDTO> patchShip(@PathVariable("id") Long id,
                                                     @PathVariable("shipId") Long shipId,
                                                     @RequestBody JsonNode patch) {
        return ResponseEntity.ok(service.patchShip(id, shipId, patch));
    }

    private ResponseEntity<GameResponseDTO> created(GameResponseDTO game) {
        return ResponseEntity.created(URI.create("/api/games/" + game.id())).body(game);
    }

}
