# Tableros por jugador y privacidad

Esta guía describe el código de trabajo de la rama `aula/seguridad-07`. Sirve
para recorrer una implementación terminada o construirla por pasos; no indica
que se haya publicado ni impartido.

## Dos formas de usar esta guía

**A. Explicar el código terminado.** Sigue [Del modelo anterior a dos
tableros](#del-modelo-anterior-a-dos-tableros) con las migraciones V9/V10 y
`domain/Board.java`; continúa por [Quién ve qué](#quién-ve-qué) con
`service/GameService.java` y `web/GameController.java`. Termina con el
[recorrido rápido](#recorrido-rápido).

**B. Construirlo por puntos de control.** Desde la raíz de `bshipAlong`,
ejecuta las pruebas indicadas después de cada paso y revisa su resultado:

1. **V9:** introduce el tablero y conserva los datos existentes. Comprueba
   migración y unicidad por tablero:
   `./mvnw -Dtest=BoardMigrationTest,BoardUniquenessTest test`
2. **V10:** añade propiedad, unión y operaciones sobre tablero propio y rival.
   Comprueba la asociación y sus reglas:
   `./mvnw -Dtest=GamePlayerAssociationTest test`
3. **Privacidad de respuesta:** aplica la proyección según el solicitante en
   listado y detalle. Comprueba el comportamiento HTTP:
   `./mvnw -Dtest=GamePrivacyHttpTest test`
 4. **Propiedad en operaciones de escritura:** protege PUT/PATCH por dueño y
    rechaza la incorporación a partidas heredadas sin propietario:
    `./mvnw -Dtest=ShipUpdateHttpTest,GamePlayerAssociationTest test`
 5. **V11:** confirma flotas, inicia por el creador, alterna turnos y registra
    el ganador: `./mvnw -Dtest=MultiplayerClosureHttpTest test`

## Recorrido rápido

Arranca la aplicación siguiendo el [README](../README.md). Registra dos cuentas
e inicia sesión con cada una. Usa el campo `accessToken` de la respuesta en la
cabecera `Authorization: Bearer <token>` en las operaciones autenticadas:

1. Con la primera cuenta, crea una partida con `POST /api/games` y el cuerpo
   `{"boardSize":10}`. Guarda la ruta de la cabecera `Location`.
2. Con la segunda, entra con `POST /api/games/{id}/join`, sin cuerpo. Cada
   jugador tiene ahora su propio tablero.
3. Con cada token, coloca un barco mediante `POST /api/games/{id}/ships`, por
   ejemplo `{"shipName":"Patrulla","length":2,"startX":0,"startY":0,"isHorizontal":true}`.
   La misma posición es válida en tableros diferentes.
4. Antes del primer ataque, prueba `PUT` y `PATCH` sobre el barco propio y
   sobre el del rival. El dueño puede editarlo; el rival y una cuenta ajena
   reciben `403` y el barco permanece igual.
 5. Cada jugador confirma con `POST /api/games/{id}/ready`. Basta una flota no
    vacía de barcos válidos: no hay una composición fija. Ya no puede cambiar
    sus barcos tras confirmar. Cuando ambos confirman, empieza el creador.
 6. Con el primer jugador, ataca el tablero rival con
    `POST /api/games/{id}/attacks` y `{"x":0,"y":0}`.
 7. Ya con un ataque registrado, consulta `GET /api/games/{id}` sin token, con
   cada participante y con una tercera cuenta que no se haya unido. Compara
   `ships` y `attacks`. Repite en `GET /api/games`, cuyo listado está paginado.

Para entrar se necesita autenticación; unirse dos veces, entrar en una partida
llena o en una terminada o cancelada produce un conflicto. Para atacar debe
haber dos flotas confirmadas, estar la partida en curso y corresponder el turno.
Una posición repetida o fuera del tablero se rechaza sin cambiar el turno.

## Del modelo anterior a dos tableros

```text
Game ──< Board ──< Ship
             └──< Attack
         Board.player ──> AppUser
```

- **V9** crea un tablero por cada partida existente y traslada a él sus barcos
  y ataques, sin inventar propietarios. Conserva transitoriamente `game_id` en
  barcos y ataques y usa claves foráneas para mantener la coherencia con el
  tablero. La unicidad del nombre de barco y de la coordenada atacada pasa de
  la partida al tablero.
- **V10** añade `board.player_id`, clave foránea anulable a `app_user`. Los
  tableros heredados pueden seguir sin dueño. Para evitar inventar la propiedad,
  no se permite entrar en una partida heredada que aún tenga un tablero sin dueño
   (`409`).
- **V11** añade `ready` al tablero y referencias al tablero creador, al que tiene
  el turno y al ganador en `game`. Las filas de partida se bloquean al modificar
  la partida, para serializar incorporaciones, confirmaciones, cambios de flota,
  ataques y cancelaciones. Las partidas con dueño anteriores a V11 carecen de
  creador y turno fiables: se pueden consultar, pero no continuar ni unir.
- Al crear una partida autenticada, su creador recibe el primer tablero; al
  unirse, el segundo jugador recibe otro. Al colocar un barco se usa el propio
  tablero; al atacar, el tablero contrario. El ataque queda asociado al
  tablero objetivo.
- Las ediciones de barcos con `PUT` o `PATCH` también comprueban que el tablero
  pertenece al usuario autenticado. El dueño puede editar; otro participante o
  una cuenta ajena recibe `403`. Un tablero legado sin dueño no admite ediciones.

## Quién ve qué

El listado y el detalle son públicos. En partidas con al menos un tablero con
dueño, `GameService.toResponse` identifica al solicitante y comprueba su
tablero antes de construir la respuesta; el rol o el filtro de la ruta no
bastan para determinar la propiedad.

| Solicitante | Respuesta en partidas con jugadores |
|---|---|
| Anónimo o cuenta no participante | `ships` y `attacks` vacíos, incluso después de `WON`. |
| Participante, también en `WON` | Solo los objetos de su propia flota y los resultados de los ataques. |

**Excepción técnica heredada:** si ningún tablero tiene dueño, se conserva la
respuesta completa anónima del modelo anterior. No se crean partidas así por
HTTP en el flujo actual y no se puede entrar en esas partidas desde el endpoint
`join`. Los identificadores `creatorBoardId`, `turnBoardId`, `winnerBoardId` y
`ownBoardId` permiten seguir el turno; cada resultado de ataque indica
`targetBoardId`. Los identificadores no contienen posiciones de barcos.

La pertenencia se comprueba en `GameService`, donde se conoce el tablero que
contiene el recurso. El filtro autentica la petición; no decide si el barco
concreto pertenece al solicitante. Por eso las lecturas, la colocación, el
ataque y también `PUT/PATCH` aplican reglas de pertenencia en el servicio.

## Comprobar el código

Desde la raíz de `bshipAlong`:

```sh
# Migración, unicidad, asociación, privacidad y propiedad en escrituras
./mvnw -Dtest=BoardMigrationTest,BoardUniquenessTest,GamePlayerAssociationTest,GamePrivacyHttpTest,ShipUpdateHttpTest,MultiplayerClosureHttpTest test

# Suite habitual con H2
./mvnw test
```

Consulta los resultados de Maven en tu ejecución; una prueba específica de
PostgreSQL puede quedar saltada en la suite habitual. Para seguir el código,
revisa `src/main/resources/db/migration/V9__create_board_inherit.sql`,
`V10__add_board_player.sql`, `V11__multiplayer_turns.sql`, `domain/Board.java`, `web/GameController.java`
y `service/GameService.java`.
