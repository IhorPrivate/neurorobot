-- The lesson presentation on the projector of a session (feature 24 guide-remote).
-- presentation_slide: 0-based slide shown in place of the lobby or the board; NULL: no presentation.
-- presentation_version: own counter, plus one per accepted presentation command (as leaderboard_version).
-- presentation_command_id: commandId of the last accepted presentation command, its replay receipt.
ALTER TABLE game_sessions
    ADD COLUMN presentation_slide      integer,
    ADD COLUMN presentation_version    bigint NOT NULL DEFAULT 0,
    ADD COLUMN presentation_command_id uuid,
    ADD CONSTRAINT ck_session_presentation_slide CHECK (presentation_slide IS NULL OR presentation_slide BETWEEN 0 AND 99),
    ADD CONSTRAINT ck_session_presentation_version CHECK (presentation_version >= 0);
