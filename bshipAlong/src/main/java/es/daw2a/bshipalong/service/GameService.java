package es.daw2a.bshipalong.service;

import es.daw2a.bshipalong.domain.AppUser;
import es.daw2a.bshipalong.domain.Attack;
import es.daw2a.bshipalong.domain.Board;
import es.daw2a.bshipalong.domain.Game;
import es.daw2a.bshipalong.domain.GameStatus;
import es.daw2a.bshipalong.domain.exceptions.GameNotFoundException;
import es.daw2a.bshipalong.dto.GameResponseDTO;
import es.daw2a.bshipalong.repository.AppUserRepository;
import es.daw2a.bshipalong.repository.AttackRepository;
import es.daw2a.bshipalong.repository.BoardRepository;
import es.daw2a.bshipalong.repository.GameRepository;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import es.daw2a.bshipalong.dto.CreateGameDTO;
import es.daw2a.bshipalong.dto.AttackDTO;

import es.daw2a.bshipalong.domain.Ship;
import es.daw2a.bshipalong.dto.PlaceShipDTO;
import es.daw2a.bshipalong.repository.ShipRepository;

import java.util.List;

import es.daw2a.bshipalong.domain.exceptions.ShipNotFoundException;
import tools.jackson.databind.JsonNode;

import es.daw2a.bshipalong.dto.PageResponseDTO;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

@Service
@Transactional
public class GameService {
    private final GameRepository repository;
    private final ShipRepository shipRepository;
    private final AttackRepository attackRepository;
    private final BoardRepository boardRepository;
    private final AppUserRepository appUserRepository;

    public GameService(GameRepository repository, ShipRepository shipRepository,
                       AttackRepository attackRepository, BoardRepository boardRepository,
                       AppUserRepository appUserRepository) {
        this.repository = repository;
        this.shipRepository = shipRepository;
        this.attackRepository = attackRepository;
        this.boardRepository = boardRepository;
        this.appUserRepository = appUserRepository;
    }

    public GameResponseDTO createGame(CreateGameDTO dto) {
        Game game = repository.save(new Game(dto.boardSize()));
        // Cada partida creada desde ahora tiene su tablero desde el principio;
        // las partidas anteriores ya heredaron el suyo con V9.
        Board board = new Board(game);
        String username = currentUsername();
        if (username != null) {
            board.setPlayer(playerByUsername(username));
        }
        boardRepository.save(board);
        if (username != null) {
            game.setCreatorBoardId(board.getId());
        }
        return toResponse(game);
    }

    public GameResponseDTO joinGame(Long gameId, String username) {
        ensureActorMatches(username);
        String effectiveUsername = username != null ? username : currentUsername();
        if (effectiveUsername == null) {
            throw new IllegalStateException("Authentication required");
        }
        AppUser player = playerByUsername(effectiveUsername);
        Game game = findGameForUpdate(gameId);
        ensureSupportedGame(game);
        if (boardRepository.findByGame_IdAndPlayer_Id(gameId, player.getId()).isPresent()) {
            throw new IllegalStateException("Already joined this game");
        }
        List<Board> boards = boardRepository.findByGame_IdOrderByIdAsc(gameId);
        if (boards.size() >= 2) {
            throw new IllegalStateException("Game is full");
        }
        if (!game.isActive() || game.getStatus() == GameStatus.WON
                || game.getStatus() == GameStatus.CANCELLED) {
            throw new IllegalStateException("Cannot join a finished or cancelled game");
        }
        // Un tablero heredado no tiene dueño: añadir otro produciría una partida mixta.
        if (boards.stream().anyMatch(board -> board.getPlayer() == null)) {
            throw new IllegalStateException("Cannot join a game with an unowned legacy board");
        }
        Board board = new Board(game);
        board.setPlayer(player);
        boardRepository.save(board);
        return toResponse(game);
    }

    public GameResponseDTO ready(Long gameId) {
        Game game = findGameForUpdate(gameId);
        if (game.getCreatorBoardId() == null) {
            throw new IllegalStateException("Legacy games cannot confirm fleets");
        }
        if (game.getStatus() != GameStatus.PENDING) {
            throw new IllegalStateException("Game is not accepting fleet confirmations");
        }
        Board own = boardForPlacement(game, currentUsername());
        if (own.getPlayer() == null || currentUsername() == null) {
            throw new AccessDeniedException("Authentication required");
        }
        if (own.isReady()) {
            throw new IllegalStateException("Fleet already confirmed");
        }
        if (shipsOf(game, own).isEmpty()) {
            throw new IllegalStateException("Fleet must contain at least one ship");
        }
        own.setReady(true);
        List<Board> boards = boardRepository.findByGame_IdOrderByIdAsc(gameId);
        if (boards.size() == 2 && boards.stream().allMatch(Board::isReady)) {
            game.setTurnBoardId(game.getCreatorBoardId());
            game.setStatus(GameStatus.IN_PROGRESS);
        }
        return toResponse(game);
    }

    private String currentUsername() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            return null;
        }
        return authentication.getName();
    }

    private AppUser playerByUsername(String username) {
        return appUserRepository.findByUsername(username)
                .orElseThrow(() -> new IllegalStateException("Authenticated user not found"));
    }

    // Tablero de la partida en el modelo heredado de V9: uno por partida.
    // Para partidas muy antiguas sin tablero, lo crea la primera vez que hace falta.
    private Board boardOf(Game game) {
        return boardRepository.findFirstByGame_Id(game.getId())
                .orElseGet(() -> {
                    Board board = new Board(game);
                    boardRepository.save(board);
                    return board;
                });
    }

    @Transactional(readOnly = true)
    public GameResponseDTO getGame(Long id) {
        return toResponse(findGame(id));
    }

    @Transactional(readOnly = true)
    public PageResponseDTO<GameResponseDTO> listGames(GameStatus status, int page, int size) {
        var pageable = PageRequest.of(page, size, Sort.by("id").ascending());
        Page<Game> games = status == null
                ? repository.findByActiveTrue(pageable)
                : repository.findByActiveTrueAndStatus(status, pageable);
        return new PageResponseDTO<>(
                games.map(this::toResponse).getContent(),
                games.getNumber(),
                games.getSize(),
                games.getTotalElements(),
                games.getTotalPages(),
                games.isFirst(),
                games.isLast());
    }

    public GameResponseDTO placeShip(Long id, PlaceShipDTO dto) {
        return placeShip(id, dto, currentUsername());
    }

    public GameResponseDTO placeShip(Long id, PlaceShipDTO dto, String username) {
        ensureActorMatches(username);
        Game game = findGameForUpdate(id);
        ensureSupportedGame(game);
        if (game.getStatus() == GameStatus.WON || game.getStatus() == GameStatus.CANCELLED) {
            throw new IllegalStateException("Cannot place ships on a finished or cancelled game");
        }

        Board board = boardForPlacement(game, username);
        ensureFleetEditable(game, board);
        validateShipConfiguration(game, board, null,
                                  dto.shipName(), dto.length(),
                                  dto.startX(), dto.startY(),
                                  dto.isHorizontal());

        Ship ship= Ship.builder()
                .game(game)
                .board(board)
                .shipName(dto.shipName())
                .length(dto.length())
                .startX(dto.startX())
                .startY(dto.startY())
                .isHorizontal(dto.isHorizontal())
                .sunk(false)
                .build();
        game.addShip(ship);
        shipRepository.save(ship);

        if (game.getCreatorBoardId() == null && game.getStatus() == GameStatus.PENDING) {
            game.setStatus(GameStatus.IN_PROGRESS);
            repository.save(game);
        }
        return toResponse(game);
    }

    private Board boardForPlacement(Game game, String username) {
        if (username == null) {
            return boardOf(game);
        }
        AppUser player = playerByUsername(username);
        return boardRepository.findByGame_IdAndPlayer_Id(game.getId(), player.getId())
                .orElseThrow(() -> new IllegalStateException("You are not part of this game"));
    }

    public GameResponseDTO replaceShip(Long gameId, Long shipId, PlaceShipDTO dto) {
        Game game = findGameForUpdate(gameId);
        ensureSupportedGame(game);
        Ship ship = findShip(gameId, shipId);
        // Comprobar el dueño antes de validar o modificar la configuración.
        ensureShipOwner(ship);
        ensureShipEditable(game, ship.getBoard());
        validateShipConfiguration(game, ship.getBoard(), shipId, dto.shipName(), dto.length(),
                dto.startX(), dto.startY(), dto.isHorizontal());

        ship.setShipName(dto.shipName());
        ship.setLength(dto.length());
        ship.setStartX(dto.startX());
        ship.setStartY(dto.startY());
        ship.setHorizontal(dto.isHorizontal());
        shipRepository.save(ship);
        return toResponse(game);
    }

    public GameResponseDTO patchShip(Long gameId, Long shipId, JsonNode patch) {
        if (patch == null || !patch.isObject()) {
            throw new IllegalArgumentException("Patch body must be a JSON object");
        }
        Game game = findGameForUpdate(gameId);
        ensureSupportedGame(game);
        Ship ship = findShip(gameId, shipId);
        // Comprobar el dueño antes de validar o modificar la configuración.
        ensureShipOwner(ship);
        ensureShipEditable(game, ship.getBoard());

        String name = ship.getShipName();
        int length = ship.getLength();
        int startX = ship.getStartX();
        int startY = ship.getStartY();
        boolean horizontal = ship.isHorizontal();
        boolean changed = false;

        for (var field : patch.properties()) {
            String key = field.getKey();
            JsonNode value = field.getValue();
            switch (key) {
                case "shipName" -> {
                    name = requireText(value, "shipName");
                    changed = true;
                }
                case "length" -> {
                    length = requireInt(value, "length");
                    changed = true;
                }
                case "startX" -> {
                    startX = requireInt(value, "startX");
                    changed = true;
                }
                case "startY" -> {
                    startY = requireInt(value, "startY");
                    changed = true;
                }
                case "isHorizontal" -> {
                    horizontal = requireBoolean(value, "isHorizontal");
                    changed = true;
                }
                default -> throw new IllegalArgumentException("Field not editable: " + key);
            }
        }
        if (!changed) {
            throw new IllegalArgumentException("No editable fields provided");
        }

        validateShipConfiguration(game, ship.getBoard(), shipId, name, length, startX, startY, horizontal);
        ship.setShipName(name);
        ship.setLength(length);
        ship.setStartX(startX);
        ship.setStartY(startY);
        ship.setHorizontal(horizontal);
        shipRepository.save(ship);
        return toResponse(game);
    }

    public GameResponseDTO attack(Long id, AttackDTO dto) {
        return attack(id, dto, currentUsername());
    }

    public GameResponseDTO attack(Long id, AttackDTO dto, String username) {
        ensureActorMatches(username);
        Game game = findGameForUpdate(id);
        ensureSupportedGame(game);
        if (game.getStatus() != GameStatus.IN_PROGRESS) {
            throw new IllegalStateException("Game is not in progress");
        }

        if (dto.x() < 0 || dto.y() < 0 || dto.x() >= game.getBoardSize() || dto.y() >= game.getBoardSize()) {
            throw new IllegalArgumentException("Position out of bounds");
        }
        Board actor = null;
        if (game.getCreatorBoardId() != null) {
            if (username == null) throw new AccessDeniedException("Authentication required");
            actor = boardForPlacement(game, username);
            if (!actor.getId().equals(game.getTurnBoardId())) {
                throw new IllegalStateException("It is not your turn");
            }
        }
        Board targetBoard = targetBoard(game, username);
        boolean alreadyAttacked = attackRepository.findByGame_Id(id).stream()
                .anyMatch(a -> a.getBoard().getId().equals(targetBoard.getId())
                        && a.getX() == dto.x() && a.getY() == dto.y());
        if (alreadyAttacked) {
            throw new IllegalArgumentException("Position already attacked");
        }

        List<Ship> ships = shipsOf(game, targetBoard);
        if(ships.isEmpty()) { throw new IllegalStateException("No ships placed yet");}
        boolean hit = ships.stream().anyMatch(s -> occupies(s, dto.x(), dto.y()));
        attackRepository.save(Attack.builder().game(game)
                .board(targetBoard)
                .x(dto.x()).y(dto.y()).hit(hit).build());
        checkSunkShips(game, targetBoard, ships);
        checkGameOver(game, ships);
        if (actor != null) {
            if (game.getStatus() == GameStatus.WON) {
                game.setWinnerBoardId(actor.getId());
                game.setTurnBoardId(null);
            } else {
                game.setTurnBoardId(targetBoard.getId());
            }
        }
        return toResponse(game);
    }

    private Board targetBoard(Game game, String username) {
        if (username == null) {
            return boardOf(game);
        }
        AppUser player = playerByUsername(username);
        Board ownBoard = boardRepository.findByGame_IdAndPlayer_Id(game.getId(), player.getId())
                .orElseThrow(() -> new IllegalStateException("You are not part of this game"));
        return boardRepository.findByGame_IdOrderByIdAsc(game.getId()).stream()
                .filter(board -> !board.getId().equals(ownBoard.getId()))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("No opponent to attack"));
    }

    private List<Ship> shipsOf(Game game, Board board) {
        return shipRepository.findByGame_Id(game.getId()).stream()
                .filter(ship -> ship.getBoard().getId().equals(board.getId()))
                .toList();
    }



    public void cancelGame(Long id) {
        Game game = findGameForUpdate(id);
        game.cancel();
        repository.save(game);
    }

    private void checkGameOver(Game game, List<Ship> ships) {
        if (!ships.isEmpty() && ships.stream().allMatch(Ship::isSunk)) {
            game.setStatus(GameStatus.WON);
            repository.save(game);
        }
    }

    private void checkSunkShips(Game game, Board board, List<Ship> ships) {
        var attacks = attackRepository.findByGame_Id(game.getId()).stream()
                .filter(attack -> attack.getBoard().getId().equals(board.getId()))
                .toList();
        for (Ship ship : ships) {
            boolean allHit = true;
            for (int i = 0; i < ship.getLength(); i++) {
                int x = ship.getStartX() + (ship.isHorizontal() ? i : 0);
                int y = ship.getStartY() + (ship.isHorizontal() ? 0 : i);
                if (attacks.stream().noneMatch(a -> a.getX() == x && a.getY() == y && a.isHit())) {
                    allHit = false;
                    break;
                }
            }
            if (allHit && !ship.isSunk()) {
                ship.setSunk(true);
                shipRepository.save(ship);
            }
        }
    }


    private boolean occupies(Ship ship, int x, int y) {
        for (int i = 0; i < ship.getLength(); i++) {
            int sx = ship.getStartX() + (ship.isHorizontal() ? i : 0);
            int sy = ship.getStartY() + (ship.isHorizontal() ? 0 : i);
            if (sx == x && sy == y) return true;
        }
        return false;
    }

    private void validateShipConfiguration(Game game, Board board, Long excludeShipId,
                                           String name, int length, int startX,
                                           int startY, boolean horizontal) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Ship name is required");
        }
        if (length < 1) {
            throw new IllegalArgumentException("Ship length must be positive");
        }
        if (startX < 0 || startY < 0
                || startX >= game.getBoardSize() || startY >= game.getBoardSize()) {
            throw new IllegalArgumentException("Position out of bounds");
        }
        if (horizontal && (long) startX + length > game.getBoardSize()) {
            throw new IllegalArgumentException("Ship does not fit horizontally");
        }
        if (!horizontal && (long) startY + length > game.getBoardSize()) {
            throw new IllegalArgumentException("Ship does not fit vertically");
        }

        List<Ship> existing = shipsOf(game, board);
        if (existing.stream()
                .filter(ship -> !isCurrent(ship, excludeShipId))
                .anyMatch(ship -> ship.getShipName().equals(name))) {
            throw new IllegalArgumentException("Ship name already used");
        }
        for (Ship other : existing) {
            if (isCurrent(other, excludeShipId)) {
                continue;
            }
            for (int i = 0; i < length; i++) {
                int x = startX + (horizontal ? i : 0);
                int y = startY + (horizontal ? 0 : i);
                if (occupies(other, x, y)) {
                    throw new IllegalArgumentException("Ships cannot overlap");
                }
            }
        }
    }

    private boolean isCurrent(Ship ship, Long excludeShipId) {
        return excludeShipId != null && excludeShipId.equals(ship.getId());
    }

    private GameResponseDTO toResponse(Game game) {
        String username = currentUsername();
        List<Board> boards = boardRepository.findByGame_IdOrderByIdAsc(game.getId());
        // Una partida es de jugadores si al menos un tablero tiene dueño. Las
        // partidas anteriores a V10 no lo tienen y conservan la respuesta
        // completa heredada; ya no se crean por HTTP.
        boolean playerGame = boards.stream().anyMatch(board -> board.getPlayer() != null);
        Board ownBoard = null;
        if (username != null) {
            AppUser player = playerByUsername(username);
            ownBoard = boards.stream()
                    .filter(board -> board.getPlayer() != null
                            && board.getPlayer().getId().equals(player.getId()))
                    .findFirst()
                    .orElse(null);
        }

        // Ni anónimos ni usuarios ajenos reciben flotas o ataques.
        if (playerGame && ownBoard == null) {
            return new GameResponseDTO(game.getId(), game.getBoardSize(), game.getStatus().name(),
                    game.getCreatedAt(), List.of(), List.of(), game.getCreatorBoardId(),
                    game.getTurnBoardId(), game.getWinnerBoardId(), null);
        }

        // No incluir objetos del rival, tampoco después de la victoria.
        Board viewerBoard = ownBoard;
        var ships = shipRepository.findByGame_Id(game.getId()).stream()
                .filter(s -> !playerGame
                        || viewerBoard != null && s.getBoard().getId().equals(viewerBoard.getId()))
                .map(this::toShipResponse)
                .toList();

        var attack = attackRepository.findByGame_Id(game.getId()).stream()
                .map(a -> new GameResponseDTO.AttackDTO(a.getId(),a.getX(), a.getY(), a.isHit(),a.getCreatedAt(),
                        a.getBoard().getId()))
                .toList();

        return new GameResponseDTO(game.getId(), game.getBoardSize(), game.getStatus().name(),
                game.getCreatedAt(), ships, attack, game.getCreatorBoardId(),
                game.getTurnBoardId(), game.getWinnerBoardId(), ownBoard == null ? null : ownBoard.getId());
    }

    private GameResponseDTO.ShipDTO toShipResponse(Ship ship) {
        return new GameResponseDTO.ShipDTO(ship.getId(), ship.getShipName(),
                ship.getLength(), ship.getStartX(), ship.getStartY(),
                ship.isHorizontal(), ship.isSunk());
    }



    private Game findGame(Long id) {
        return repository.findById(id).filter(Game::isActive)
                .orElseThrow(() -> new GameNotFoundException(id));
    }

    private Game findGameForUpdate(Long id) {
        return repository.findForUpdate(id).filter(Game::isActive)
                .orElseThrow(() -> new GameNotFoundException(id));
    }

    private void ensureActorMatches(String username) {
        String current = currentUsername();
        if (current != null && username != null && !current.equals(username)) {
            throw new AccessDeniedException("Actor does not match authenticated user");
        }
    }

    // V10 owned games have no trustworthy creator/turn. Do not invent one.
    private void ensureSupportedGame(Game game) {
        if (game.getCreatorBoardId() == null && boardRepository.findByGame_IdOrderByIdAsc(game.getId())
                .stream().anyMatch(board -> board.getPlayer() != null)) {
            throw new IllegalStateException("Pre-V11 owned game cannot be continued");
        }
    }

    private void ensureFleetEditable(Game game, Board board) {
        if (game.getCreatorBoardId() != null && (board.isReady() || game.getStatus() != GameStatus.PENDING)) {
            throw new IllegalStateException("Confirmed fleet cannot be changed");
        }
    }

    private Ship findShip(Long gameId, Long shipId) {
        Ship ship = shipRepository.findById(shipId)
                .orElseThrow(() -> new ShipNotFoundException(shipId));
        if (!ship.getGame().getId().equals(gameId)) {
            throw new ShipNotFoundException(shipId);
        }
        return ship;
    }

    // Sin usuario o sin dueño no hay autorización, tampoco en partidas heredadas.
    private void ensureShipOwner(Ship ship) {
        String username = currentUsername();
        AppUser owner = ship.getBoard() == null ? null : ship.getBoard().getPlayer();
        if (username == null || owner == null || !username.equals(owner.getUsername())) {
            throw new AccessDeniedException("Only the board owner can edit this ship");
        }
    }

    private void ensureShipEditable(Game game, Board board) {
        ensureFleetEditable(game, board);
        if (!game.isActive() || game.getStatus() == GameStatus.WON
                || game.getStatus() == GameStatus.CANCELLED) {
            throw new IllegalStateException("Cannot edit ships on a finished or cancelled game");
        }
        if (!attackRepository.findByGame_Id(game.getId()).isEmpty()) {
            throw new IllegalStateException("Cannot edit ships after the first attack");
        }
    }

    private String requireText(JsonNode value, String field) {
        if (value.isNull()) {
            throw new IllegalArgumentException(field + " must not be null");
        }
        if (!value.isTextual()) {
            throw new IllegalArgumentException(field + " must be a string");
        }
        return value.asText();
    }

    private int requireInt(JsonNode value, String field) {
        if (value.isNull()) {
            throw new IllegalArgumentException(field + " must not be null");
        }
        if (!value.isIntegralNumber()) {
            throw new IllegalArgumentException(field + " must be an integer");
        }
        if (!value.canConvertToInt()) {
            throw new IllegalArgumentException(field + " is outside the integer range");
        }
        return value.asInt();
    }

    private boolean requireBoolean(JsonNode value, String field) {
        if (value.isNull()) {
            throw new IllegalArgumentException(field + " must not be null");
        }
        if (!value.isBoolean()) {
            throw new IllegalArgumentException(field + " must be a boolean");
        }
        return value.asBoolean();
    }
}
