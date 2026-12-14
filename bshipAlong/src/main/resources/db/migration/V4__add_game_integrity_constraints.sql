ALTER TABLE ship
    ADD CONSTRAINT uk_ship_game_name UNIQUE (game_id, ship_name);

ALTER TABLE attack
    ADD CONSTRAINT uk_attack_game_point UNIQUE (game_id, x, y);
