# Informe de práctica: ¿quién puede modificar una flota?

## 0. Entorno y verificación del corte

- **Repositorio:** `https://github.com/IES-Rafael-Alberti/bshipAlong.git`
- **Commit verificado (`git rev-parse HEAD`):** `cf09a6ff793e7bd305c7beef15ae0656dd22eff1` (comienza por `cf09a6f`).
- **Entorno local:** Java `25.0.4`, Maven Wrapper (`./mvnw`), clave JWT efímera generada en local con `openssl rand -base64 32` en `APP_SECURITY_JWT_SECRET`, base de datos H2 en memoria en `http://localhost:8080`.
- **Seguridad del informe:** todas las pruebas se han ejecutado exclusivamente contra la instancia local con dos cuentas de prueba propias (`jugador_alfa` y `jugador_beta`). No se incluyen contraseñas, claves JWT, tokens ni cabeceras `Authorization`.

---

## 1. Preparar una partida

### 1.1 Registro y autenticación

Se registraron dos cuentas con rol `PLAYER` y credenciales distintas, obteniendo sus respectivos tokens Bearer mediante login:

| Paso | Operación | Cuenta | HTTP | Resultado |
|---|---|---|---|---|
| Registro jugador 1 | `POST /auth/register` | `jugador_alfa` | `201 Created` | Cuenta creada |
| Registro jugador 2 | `POST /auth/register` | `jugador_beta` | `201 Created` | Cuenta creada |
| Login jugador 1 | `POST /auth/login` | `jugador_alfa` | `200 OK` | `tokenType: "Bearer"` (token omitido) |
| Login jugador 2 | `POST /auth/login` | `jugador_beta` | `200 OK` | `tokenType: "Bearer"` (token omitido) |

### 1.2 Creación de partida, unión y colocación de barcos

1. **`jugador_alfa` crea la partida** con `POST /api/games` y cuerpo `{"boardSize": 10}`:
   - **Estado HTTP:** `201 Created`
   - **Cabecera `Location`:** `/api/games/1`
   - **Identificadores iniciales:** `id = 1`, `status = "PENDING"`, `creatorBoardId = 1`, `ownBoardId = 1`, `turnBoardId = null`, `winnerBoardId = null`.
2. **`jugador_beta` se une** con `POST /api/games/1/join`:
   - **Estado HTTP:** `200 OK`
   - **Identificadores devueltos al rival:** `id = 1`, `status = "PENDING"`, `creatorBoardId = 1`, `ownBoardId = 2`.
3. **Colocación de un barco válido en cada tablero** (`POST /api/games/1/ships`):
   - `jugador_alfa` coloca `Destructor` (`length: 2, startX: 0, startY: 0, isHorizontal: true`) → **`201 Created`**, barco con `id = 1`.
   - `jugador_beta` coloca `Fragata` (`length: 2, startX: 5, startY: 5, isHorizontal: true`) → **`201 Created`**, barco con `id = 2`.

### 1.3 Evidencia inicial del barco de `jugador_alfa` (antes de confirmar flotas)

Lectura mediante `GET /api/games/1` autenticado como `jugador_alfa` → **`200 OK`**:

```json
{
  "id": 1,
  "boardSize": 10,
  "status": "PENDING",
  "createdAt": "2026-12-14T12:13:40.115254",
  "ships": [
    {
      "id": 1,
      "shipName": "Destructor",
      "length": 2,
      "startX": 0,
      "startY": 0,
      "isHorizontal": true,
      "sunk": false
    }
  ],
  "attacks": [],
  "creatorBoardId": 1,
  "turnBoardId": null,
  "winnerBoardId": null,
  "ownBoardId": 1
}
```

---

## 2. Contrastar la propiedad

Todos los controles de este apartado se ejecutaron **antes de confirmar ninguna flota** (`status = "PENDING"`, `ready = false`) y utilizando cuerpos JSON válidos sobre el barco real `id = 1` de la partida `id = 1` (propiedad de `jugador_alfa`, tablero `1`).

### 2.1 Tabla de controles ejecutados

| Control | Actor | Operación y cuerpo enviado | HTTP | Respuesta / Resultado | Lectura posterior como dueño (`GET /api/games/1`) |
|---|---|---|---|---|---|
| **Positivo (PUT)** | `jugador_alfa` (dueño) | `PUT /api/games/1/ships/1`<br>`{"shipName":"Crucero","length":3,"startX":1,"startY":1,"isHorizontal":false}` | `200 OK` | Barco reemplazado completamente | Confirmado: `Crucero`, longitud `3`, `(1, 1)`, vertical (`isHorizontal: false`) |
| **Positivo (PATCH)** | `jugador_alfa` (dueño) | `PATCH /api/games/1/ships/1`<br>`{"startY":2}` | `200 OK` | Solo se actualiza `startY` a `2` | Confirmado: `Crucero`, longitud `3`, `(1, 2)`, vertical (`isHorizontal: false`) |
| **Negativo (PUT)** | `jugador_beta` (rival) | `PUT /api/games/1/ships/1`<br>`{"shipName":"Saboteado","length":2,"startX":3,"startY":3,"isHorizontal":true}` | `403 Forbidden` | `{"error":"FORBIDDEN","message":"Only the board owner can edit this ship"}` | **Sin cambios:** sigue siendo `Crucero`, longitud `3`, `(1, 2)`, vertical |
| **Negativo (PATCH)** | `jugador_beta` (rival) | `PATCH /api/games/1/ships/1`<br>`{"shipName":"SaboteadoPatch","startX":4}` | `403 Forbidden` | `{"error":"FORBIDDEN","message":"Only the board owner can edit this ship"}` | **Sin cambios:** sigue siendo `Crucero`, longitud `3`, `(1, 2)`, vertical |

### 2.2 Comparativa campo a campo (antes y después)

| Momento (lectura de `jugador_alfa`, `GET /api/games/1`) | `shipName` | `length` | `startX` | `startY` | `isHorizontal` | `sunk` |
|---|---|---|---|---|---|---|
| Estado inicial (tras `POST /ships`) | `Destructor` | `2` | `0` | `0` | `true` | `false` |
| Tras **PUT** del dueño (`200 OK`) | `Crucero` | `3` | `1` | `1` | `false` | `false` |
| Tras **PATCH** del dueño (`200 OK`) | `Crucero` | `3` | `1` | `2` | `false` | `false` |
| Tras **PUT** del rival (`403 Forbidden`) | `Crucero` | `3` | `1` | `2` | `false` | `false` |
| Tras **PATCH** del rival (`403 Forbidden`) | `Crucero` | `3` | `1` | `2` | `false` | `false` |

### 2.3 Evidencias JSON del control negativo y verificación por el dueño

Respuesta al `PUT` del rival (`403 Forbidden`):
```json
{
  "error": "FORBIDDEN",
  "message": "Only the board owner can edit this ship",
  "timestamp": "2026-12-14T11:13:40.489821900Z"
}
```

Respuesta al `PATCH` del rival (`403 Forbidden`):
```json
{
  "error": "FORBIDDEN",
  "message": "Only the board owner can edit this ship",
  "timestamp": "2026-12-14T11:13:40.561335200Z"
}
```

Objeto `ships[0]` leído por `jugador_alfa` tras ambos intentos fallidos del rival (`GET /api/games/1` → `200 OK`):
```json
{
  "id": 1,
  "shipName": "Crucero",
  "length": 3,
  "startX": 1,
  "startY": 2,
  "isHorizontal": false,
  "sunk": false
}
```

> **Nota de verificación:** La comprobación de integridad se realiza siempre con la cuenta propietaria (`jugador_alfa`). La respuesta de `GET /api/games/1` vista por `jugador_beta` oculta por diseño la flota de `jugador_alfa` (solo devuelve `Fragata`), por lo que no ver cambios desde la cuenta del rival no demostraría que el barco no hubiese sido alterado.

---

## 3. Completar el recorrido de juego

### 3.1 Confirmación de flotas y separación frente a la regla de estado

1. **`jugador_alfa` confirma su flota:** `POST /api/games/1/ready` → **`200 OK`**. Como falta el rival, la partida sigue en `status = "PENDING"` y `turnBoardId = null`.
2. **Comprobación de regla de estado (separada de la propiedad):** con su propia cuenta, `jugador_alfa` intenta `PATCH /api/games/1/ships/1` con `{"startY": 3}`:
   - **Estado HTTP:** `409 Conflict`
   - **Cuerpo:** `{"error": "CONFLICT", "message": "Confirmed fleet cannot be changed"}`
   - Esto demuestra que, una vez confirmada la flota, ni siquiera el propietario puede modificarla, y que el motivo es una regla de estado (`409`), no de propiedad (`403`).
3. **`jugador_beta` confirma su flota:** `POST /api/games/1/ready` → **`200 OK`**. Al quedar ambas flotas confirmadas:
   - `status` pasa a `"IN_PROGRESS"`.
   - `turnBoardId` se fija en `1`, que coincide con `creatorBoardId = 1` (**empieza el creador, `jugador_alfa`**).

### 3.2 Secuencia de turnos, ataques y victoria

Posiciones finales antes de atacar:
- Tablero `1` (`jugador_alfa`): `Crucero` en `(1, 2), (1, 3), (1, 4)`.
- Tablero `2` (`jugador_beta`): `Fragata` en `(5, 5), (6, 5)`.

| Turno | Atacante | Petición | HTTP | `targetBoardId` | `hit` | `status` tras ataque | `turnBoardId` tras ataque | `winnerBoardId` |
|---|---|---|---|---|---|---|---|---|
| 1 | `jugador_alfa` (tablero `1`) | `POST /api/games/1/attacks` `{"x":5,"y":5}` | `201 Created` | `2` | `true` | `IN_PROGRESS` | `2` | `null` |
| 2 | `jugador_beta` (tablero `2`) | `POST /api/games/1/attacks` `{"x":0,"y":0}` | `201 Created` | `1` | `false` | `IN_PROGRESS` | `1` | `null` |
| 3 | `jugador_alfa` (tablero `1`) | `POST /api/games/1/attacks` `{"x":6,"y":5}` | `201 Created` | `2` | `true` (hunde `Fragata`) | `WON` | `null` | `1` |

**Ganador:** `jugador_alfa` (`winnerBoardId = 1`, coincidente con `creatorBoardId = 1`). Al hundirse el último barco del tablero objetivo, el turno no pasa al rival sino que queda en `null` y la partida cierra en `WON`.

### 3.3 Comparación de `GET /api/games/1` según solicitante (en curso y al finalizar)

| Momento | Solicitante | HTTP | `status` | `ownBoardId` | `ships` visibles | `attacks` visibles | Metadatos (`creatorBoardId` / `turnBoardId` / `winnerBoardId`) |
|---|---|---|---|---|---|---|---|
| **En curso** (tras turno 1) | Sin autenticar (anónimo) | `200 OK` | `IN_PROGRESS` | `null` | `[]` (vacío) | `[]` (vacío) | `1` / `2` / `null` |
| **En curso** (tras turno 1) | `jugador_alfa` | `200 OK` | `IN_PROGRESS` | `1` | Solo `Crucero` (`sunk: false`) | 1 ataque: `(5,5) hit:true` sobre tablero `2` | `1` / `2` / `null` |
| **En curso** (tras turno 1) | `jugador_beta` | `200 OK` | `IN_PROGRESS` | `2` | Solo `Fragata` (`sunk: false`) | 1 ataque: `(5,5) hit:true` sobre tablero `2` | `1` / `2` / `null` |
| **Finalizada** (`WON`) | Sin autenticar (anónimo) | `200 OK` | `WON` | `null` | `[]` (vacío) | `[]` (vacío) | `1` / `null` / `1` |
| **Finalizada** (`WON`) | `jugador_alfa` | `200 OK` | `WON` | `1` | Solo `Crucero` (`sunk: false`) | Los 3 ataques con su `targetBoardId` | `1` / `null` / `1` |
| **Finalizada** (`WON`) | `jugador_beta` | `200 OK` | `WON` | `2` | Solo `Fragata` (`sunk: true`) | Los 3 ataques con su `targetBoardId` | `1` / `null` / `1` |

**Conclusión de visibilidad:**
- El **usuario sin autenticar** (y cualquier cuenta que no participe) solo recibe metadatos públicos de la partida (`id`, `boardSize`, `status`, `createdAt`, `creatorBoardId`, `turnBoardId`, `winnerBoardId`) con `ships: []`, `attacks: []` y `ownBoardId: null`, tanto durante la partida como tras finalizar en `WON`.
- Cada **participante** ve únicamente su propia flota (`ships` filtrados por `ownBoardId`) y el historial completo de resultados de ataques (`attacks` con `targetBoardId`), **sin revelar jamás los objetos de barcos del rival**, ni siquiera cuando la partida ha terminado (`WON`).

---

## 4. Rastrear y explicar (análisis del corte `cf09a6f`)

### 4.1 Rutas que exigen autenticación, rutas que exigen rol y por qué autenticarse no demuestra propiedad

La política de acceso HTTP se configura en `src/main/java/es/daw2a/bshipalong/config/ApiSecurityConfiguration.java`, método `apiFilterChain` (líneas 80–108):

```java
.authorizeHttpRequests(auth -> auth
        .requestMatchers(HttpMethod.POST, "/auth/login", "/auth/register").permitAll()
        .requestMatchers(HttpMethod.GET, "/api/games", "/api/games/**").permitAll()
        .requestMatchers(HttpMethod.GET, "/api/users").hasRole("ADMIN")
        .requestMatchers(HttpMethod.POST, "/api/users").hasRole("ADMIN")
        .requestMatchers(HttpMethod.DELETE, "/api/users/{id}").hasRole("ADMIN")
        .requestMatchers(HttpMethod.DELETE, "/api/games/{id}").hasRole("ADMIN")
        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
        .anyRequest().authenticated())
```

- **Exigencia de autenticación:** cualquier ruta que no coincida con `permitAll()` cae en `.anyRequest().authenticated()` (línea 103), incluyendo `POST /api/games`, `POST /api/games/{id}/join`, `POST /api/games/{id}/ships`, `PUT/PATCH /api/games/{id}/ships/{shipId}`, `POST /api/games/{id}/ready`, `POST /api/games/{id}/attacks` y `GET /auth/me`. La validación del token la hace `JwtAuthFilter.doFilterInternal` (`src/main/java/es/daw2a/bshipalong/security/JwtAuthFilter.java`, líneas 33–79), que verifica la firma/caducidad del JWT y consulta la cuenta activa y sus roles en `AppUserRepository.findWithRolesByUsername` (líneas 60–71).
- **Exigencia de rol:** se declara con `.hasRole("ADMIN")` en las líneas 94–98 de `ApiSecurityConfiguration.java` para gestión de usuarios (`/api/users`, `/api/users/{id}`) y cancelación de partidas (`DELETE /api/games/{id}`).
- **Por qué estar autenticado no demuestra ser dueño de un barco:** el filtro de seguridad solo valida *quién* hace la petición (`username`) y qué *roles globales* tiene (`ROLE_PLAYER`, `ROLE_ADMIN`), pero desconoce qué `Board` o `Ship` concreto pertenece a ese usuario en base de datos. Tanto `jugador_alfa` como `jugador_beta` (o una tercera cuenta ajena) pasan el filtro con un JWT válido y rol `PLAYER`; la propiedad sobre un recurso específico (`shipId`) solo puede comprobarse en la capa de negocio (`GameService`) consultando las relaciones persistidas.

---

### 4.2 Flujo de `PUT` y `PATCH`, modelo de relaciones y comprobación de propiedad

#### Recorrido desde controlador hasta servicio
1. **Controlador (`src/main/java/es/daw2a/bshipalong/web/GameController.java`):**
   - `PUT /api/games/{id}/ships/{shipId}` → `replaceShip` (líneas 89–94) delega en `service.replaceShip(id, shipId, dto)`.
   - `PATCH /api/games/{id}/ships/{shipId}` → `patchShip` (líneas 96–101) delega en `service.patchShip(id, shipId, patch)`.
2. **Servicio (`src/main/java/es/daw2a/bshipalong/service/GameService.java`):**
   - En `replaceShip` (líneas 223–240) y `patchShip` (líneas 242–299), el orden de operaciones es:
     1. Bloquear y cargar la partida activa: `findGameForUpdate(gameId)`.
     2. Verificar compatibilidad del esquema de partida: `ensureSupportedGame(game)`.
     3. Cargar el barco verificando que pertenece a `gameId`: `findShip(gameId, shipId)` (líneas 541–548).
     4. **Comprobar propiedad del barco antes de validar o editar:** `ensureShipOwner(ship)` (líneas 228 y 250).
     5. Comprobar reglas de estado de la partida/flota: `ensureShipEditable(game, ship.getBoard())` (líneas 229 y 251).
     6. Validar geometría, nombres y solapamientos (`validateShipConfiguration`) y guardar.

#### Relación entre barco, tablero y jugador
- `Ship` (`src/main/java/es/daw2a/bshipalong/domain/Ship.java`, líneas 16–25) tiene `@ManyToOne private Game game` y `@ManyToOne private Board board` (`board_id` no nulo).
- `Board` (`src/main/java/es/daw2a/bshipalong/domain/Board.java`, líneas 17–24) tiene `@ManyToOne private Game game` y `@ManyToOne private AppUser player` (`player_id` anulable para compatibilidad con tableros heredados pre-V10).
- Cadena de propiedad: `Ship → Board → AppUser` (`ship.getBoard().getPlayer()`).

#### Comprobación que impide editar barcos ajenos y caso sin propietario
En `GameService.ensureShipOwner` (líneas 550–557):

```java
// Sin usuario o sin dueño no hay autorización, tampoco en partidas heredadas.
private void ensureShipOwner(Ship ship) {
    String username = currentUsername();
    AppUser owner = ship.getBoard() == null ? null : ship.getBoard().getPlayer();
    if (username == null || owner == null || !username.equals(owner.getUsername())) {
        throw new AccessDeniedException("Only the board owner can edit this ship");
    }
}
```

- Si el solicitante no coincide con `owner.getUsername()`, se lanza `AccessDeniedException`, que `GlobalExceptionHandler.forbidden` (`src/main/java/es/daw2a/bshipalong/web/GlobalExceptionHandler.java`, líneas 29–32) convierte en `403 Forbidden`.
- **Si el tablero no tiene propietario (`owner == null`)**, como ocurre en tableros heredados anteriores a V10, la condición `owner == null` se cumple y **también se rechaza con `AccessDeniedException` (`403 Forbidden`)**, impidiendo editar barcos sin dueño. Este comportamiento está cubierto explícitamente en `ShipUpdateHttpTest.legacyBoardRejectsUpdatesAndJoining` (`src/test/java/es/daw2a/bshipalong/web/ShipUpdateHttpTest.java`, líneas 156–176).

---

### 4.3 Comprobaciones distintas de la propiedad que impiden editar una flota

Además de `ensureShipOwner`, `GameService` aplica las siguientes restricciones:

1. **Partida heredada pre-V11 con dueño (`ensureSupportedGame`, líneas 528–533):** si `creatorBoardId == null` pero existe algún tablero con dueño, lanza `IllegalStateException("Pre-V11 owned game cannot be continued")` (`409 Conflict`).
2. **Flota confirmada o partida fuera de `PENDING` (`ensureFleetEditable`, líneas 535–539, invocada desde `ensureShipEditable` línea 560):**
   ```java
   if (game.getCreatorBoardId() != null && (board.isReady() || game.getStatus() != GameStatus.PENDING)) {
       throw new IllegalStateException("Confirmed fleet cannot be changed");
   }
   ```
   Produce `409 Conflict` incluso para el dueño (comprobado en el apartado 3.1).
3. **Partida terminada o cancelada (`ensureShipEditable`, líneas 561–564):** si `!game.isActive() || status == WON || status == CANCELLED`, lanza `IllegalStateException("Cannot edit ships on a finished or cancelled game")` (`409 Conflict`).
4. **Existencia de ataques previos (`ensureShipEditable`, líneas 565–567):** si `!attackRepository.findByGame_Id(game.getId()).isEmpty()`, lanza `IllegalStateException("Cannot edit ships after the first attack")` (`409 Conflict`), verificado en `ShipUpdateHttpTest.editAfterAttackReturns409ThroughHttp` (líneas 93–112).
5. **Validaciones de configuración y entrada:** `validateShipConfiguration` (líneas 416–454: nombre obligatorio y único en el tablero, longitud positiva, dentro de límites, sin solapamiento) y parseo estricto en `patchShip` (`requireText`, `requireInt`, `requireBoolean`, campos editables), que lanzan `IllegalArgumentException` → `400 Bad Request`.

**Por qué el contraste del apartado 2 debe hacerse antes de confirmar las flotas:**
- Porque una vez confirmada la flota (`board.isReady() == true`), `ensureFleetEditable` bloquea las ediciones incluso para el propietario con `409 Conflict`, impidiendo verificar el **control positivo** (`200 OK`).
- Mantener la flota sin confirmar (`PENDING`) aísla la variable de **propiedad** (`ensureShipOwner` → `403`) y evita confundir un rechazo por regla de estado con un rechazo por falta de permisos.

---

### 4.4 Visibilidad de flotas en lecturas, insuficiencia de respuestas vacías y excepción de tableros heredados

La proyección de respuesta se centraliza en `GameService.toResponse(Game game)` (líneas 460–500), utilizada tanto en `getGame` como en `listGames`:

```java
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
```

- **Decisión de visibilidad:**
  - Si la partida tiene jugadores (`playerGame == true`) y el solicitante es anónimo o no participa (`ownBoard == null`), devuelve `ships = []`, `attacks = []` y `ownBoardId = null`.
  - Si participa (`ownBoard != null`), filtra `ships` para devolver solo los de su propio tablero (`s.getBoard().getId().equals(viewerBoard.getId())`) y devuelve todos los `attacks` con su `targetBoardId`.
- **Por qué una respuesta vacía no demuestra que no hubo modificación:** porque en una partida con jugadores, un usuario anónimo o ajeno siempre recibe `ships: []` aunque existan barcos (como comprueba `GamePrivacyHttpTest.anonymousDetailOfPlayerGameHidesFleetAndAttacks`, líneas 58–71), y el rival solo recibe sus propios barcos, nunca los del dueño. Por ello, para demostrar que un intento de edición no alteró el barco es imprescindible consultar con la cuenta propietaria (o inspeccionar el repositorio en pruebas, como en `ShipUpdateHttpTest.nonOwnersCannotUpdateShip`, líneas 146–152).
- **Excepción de los tableros heredados sin dueño (pre-V10):** si ningún tablero de la partida tiene `player != null`, entonces `playerGame` es `false` (línea 466) y el filtro `!playerGame` (línea 487) deja pasar todos los barcos y ataques de forma anónima para mantener compatibilidad histórica. Sin embargo, no se pueden crear partidas nuevas así por HTTP, `joinGame` rechaza unirse con `409` (`GameService.java`, líneas 93–95) y `ensureShipOwner` rechaza cualquier edición con `403`. Esta excepción **no aplica a nuestra partida nueva**, donde ambos tableros tienen propietario desde creación/unión.

---

### 4.5 Diferenciación entre falta de autenticación, autorización y regla de estado

| Categoría | Código HTTP habitual | Dónde se produce en el código | Prueba / Evidencia concreta |
|---|---|---|---|
| **Falta de autenticación** (identidad ausente o inválida) | `401 Unauthorized` | `ApiSecurityConfiguration.apiFilterChain` (L103–105, `BearerTokenAuthenticationEntryPoint`) y `JwtAuthFilter.doFilterInternal` (L39–67, token ausente/inválido/cuenta inactiva). | En local: `POST /api/games` sin cabecera `Authorization` devolvió **`401 Unauthorized`** con cuerpo vacío. |
| **Falta de autorización por rol** (autenticado, sin rol `ADMIN`) | `403 Forbidden` | `ApiSecurityConfiguration.apiFilterChain` (L94–98, `.hasRole("ADMIN")`). | En local: `DELETE /api/games/1` autenticado como `jugador_alfa` (`ROLE_PLAYER`) devolvió **`403 Forbidden`** (respuesta estándar de Spring Security: `{"status":403,"error":"Forbidden","path":"/api/games/1"}`). |
| **Falta de autorización por propiedad** (autenticado, recurso ajeno) | `403 Forbidden` | `GameService.ensureShipOwner` (L551–557) lanza `AccessDeniedException`, mapeada por `GlobalExceptionHandler.forbidden` (L29–32). | En local (apartado 2): `PUT`/`PATCH` de `jugador_beta` sobre el barco `1` devolvió **`403 Forbidden`** con `{"error":"FORBIDDEN","message":"Only the board owner can edit this ship"}`. También probado en `ShipUpdateHttpTest.nonOwnersCannotUpdateShip`. |
| **Regla de estado del dominio** (autorizado, pero la partida/flota no admite la acción) | `409 Conflict` | `GameService` lanza `IllegalStateException` (`ensureFleetEditable` L537, `ensureShipEditable` L563/L566, `attack` L321, `joinGame` L82–95), mapeada por `GlobalExceptionHandler.conflict` (L33–36). | En local (apartado 3.1): `PATCH` de `jugador_alfa` sobre su propio barco tras `POST /ready` devolvió **`409 Conflict`** con `{"error":"CONFLICT","message":"Confirmed fleet cannot be changed"}`. También probado en `ShipUpdateHttpTest.editAfterAttackReturns409ThroughHttp`. |

**Por qué no debe deducirse la causa solo por el número HTTP:** un mismo código `403` puede provenir de la capa de filtro por falta de rol (`hasRole("ADMIN")`) o de la capa de servicio por falta de propiedad (`ensureShipOwner`), y el formato del cuerpo de error incluso difiere entre ambos casos. Del mismo modo, un rechazo sobre `/ships/{shipId}` solo puede diagnosticarse con precisión revisando la carga útil (`error` y `message`), la ruta en el código y las pruebas asociadas.

---

## 5. Verificación adicional con pruebas automatizadas del repositorio

Se ejecutó la batería de pruebas HTTP de autorización, privacidad y cierre multijugador del propio corte `cf09a6f`:

```sh
./mvnw -Dtest=ShipUpdateHttpTest,GamePrivacyHttpTest,MultiplayerClosureHttpTest test
```

**Resultado:** `Tests run: 10, Failures: 0, Errors: 0, Skipped: 0` (`BUILD SUCCESS`, incluyendo los 5 tests de `ShipUpdateHttpTest`, junto con `GamePrivacyHttpTest` y `MultiplayerClosureHttpTest`).
