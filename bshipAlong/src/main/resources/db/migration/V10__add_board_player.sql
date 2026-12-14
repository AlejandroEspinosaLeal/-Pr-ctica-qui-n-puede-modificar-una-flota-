ALTER TABLE board ADD COLUMN player_id BIGINT;
ALTER TABLE board ADD CONSTRAINT fk_board_player FOREIGN KEY (player_id) REFERENCES app_user(id);
