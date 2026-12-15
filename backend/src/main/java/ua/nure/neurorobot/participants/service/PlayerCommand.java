package ua.nure.neurorobot.participants.service;

import java.util.UUID;

/**
 * A player command on its way through the pipeline (architecture section b.3).
 *
 * @param participantId        from the principal, never from the request body
 * @param commandId            idempotency key chosen by the client
 * @param expectedStateVersion participant state version the client saw
 * @param commandType          stable name, for example {@code PATCH_WEIGHTS}; stored in command_receipts
 * @param request              the request DTO; its canonical JSON gives request_hash
 * @param successStatus        HTTP status of the first answer (200, 201 or 202); stored for replays
 */
public record PlayerCommand(
        UUID participantId, UUID commandId, long expectedStateVersion, String commandType, Object request, int successStatus) {}
